package com.nuvio.app.features.streams

import com.nuvio.app.features.plugins.PluginRuntimeResult
import com.nuvio.app.features.plugins.PluginScraper
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RequestedEpisodeMatchTest {
    private fun animeScraper(numbering: String) = PluginScraper(
        id = "https://example.invalid/anime/manifest.json:example-anime",
        repositoryUrl = "https://example.invalid/anime/manifest.json",
        name = "Example Anime",
        description = "test",
        version = "1",
        filename = "example.js",
        supportedTypes = listOf("anime"),
        enabled = true,
        manifestEnabled = true,
        animeEpisodeNumbering = numbering,
        code = "",
    )

    @Test fun externalPluginPlayerOpensInBrowserInsteadOfNativePlayer() {
        val url = "https://example.invalid/player.php?data=example"
        val stream = PluginRuntimeResult(title = "Foo S1E1", url = url, type = "external")
            .toStreamItem(animeScraper("season-local"))
        assertTrue(stream.shouldOpenExternally)
        assertNull(stream.playableDirectUrl)
        assertEquals(url, stream.externalOpenUrl)
        val unsafe = PluginRuntimeResult(title = "Foo", url = "javascript:alert(1)", type = "external")
            .toStreamItem(animeScraper("season-local"))
        assertNull(unsafe.playableDirectUrl)
        assertNull(unsafe.externalOpenUrl)
    }

    @Test fun rejectsExplicitlyDifferentSeasonOrEpisode() {
        val result = PluginRuntimeResult(
            title = "Attack on Titan (2013) S2E12",
            url = "https://example.invalid/video.m3u8",
        )

        assertFalse(result.matchesRequestedEpisode(season = 2, episode = 1))
        assertTrue(result.matchesRequestedEpisode(season = 2, episode = 12))
    }

    @Test fun acceptsMatchingAndUnnumberedResults() {
        val matching = PluginRuntimeResult(title = "Attack on Titan S02.E01", url = "https://example.invalid/matching.m3u8")
        val unnumbered = PluginRuntimeResult(title = "Attack on Titan - 1080p", url = "https://example.invalid/unnumbered.m3u8")

        assertTrue(matching.matchesRequestedEpisode(season = 2, episode = 1))
        assertTrue(unnumbered.matchesRequestedEpisode(season = 2, episode = 1))
    }

    @Test fun parsesCommonWrittenSeasonAndEpisodeLabels() {
        val seasonEpisodeFormats = listOf(
            "Attack on Titan Season 2 Episode 12",
            "Attack on Titan S2 Ep 12",
            "Attack on Titan 2x12",
            "Attack on Titan - E12",
        )

        seasonEpisodeFormats.forEachIndexed { index, title ->
            val result = PluginRuntimeResult(title = title, url = "https://example.invalid/$index.m3u8")
            assertTrue(result.matchesRequestedEpisode(season = 2, episode = 12), title)
            assertFalse(result.matchesRequestedEpisode(season = 2, episode = 13), title)
        }

        val wrongEpisode = PluginRuntimeResult(
            title = "Attack on Titan - Episode 9 - 1080p",
            url = "https://example.invalid/wrong.m3u8",
        )
        assertFalse(wrongEpisode.matchesRequestedEpisode(season = 2, episode = 12))
    }

    @Test fun matchesVerifiedAbsoluteAnimeCoordinateOnlyForAbsoluteProviders() {
        val result = PluginRuntimeResult(
            title = "Naruto S1E91",
            url = "https://example.invalid/video.m3u8",
        )

        assertTrue(result.matchesRequestedAnimeEpisode(animeScraper("absolute"), 2, 1, 91))
        assertFalse(result.matchesRequestedAnimeEpisode(animeScraper("season-local"), 2, 1, 91))
        assertFalse(result.matchesRequestedAnimeEpisode(animeScraper("absolute"), 2, 1, 92))
    }

    @Test fun episodeOnlyLabelsFollowTheProvidersAnimeNumberingMode() {
        val absoluteEpisode = PluginRuntimeResult(
            title = "Naruto Episode 91",
            url = "https://example.invalid/absolute.m3u8",
        )
        val wrongAbsoluteEpisode = PluginRuntimeResult(
            title = "Naruto Episode 1",
            url = "https://example.invalid/wrong-absolute.m3u8",
        )

        assertTrue(absoluteEpisode.matchesRequestedAnimeEpisode(animeScraper("absolute"), 2, 1, 91))
        assertFalse(wrongAbsoluteEpisode.matchesRequestedAnimeEpisode(animeScraper("absolute"), 2, 1, 91))
        assertFalse(absoluteEpisode.matchesRequestedAnimeEpisode(animeScraper("season-local"), 2, 1, 91))
        assertTrue(wrongAbsoluteEpisode.matchesRequestedAnimeEpisode(animeScraper("season-local"), 2, 1, 91))
        assertFalse(wrongAbsoluteEpisode.matchesRequestedAnimeEpisode(animeScraper("absolute"), 2, 1, null))
    }

    @Test fun animeEntryProviderResultsUseTheEntryEpisodeNumber() {
        val scraper = animeScraper("absolute")
        val correct = PluginRuntimeResult(title = "Re:ZERO Season 4 - Episode 4", url = "https://example.invalid/4.m3u8")
        val wrong = PluginRuntimeResult(title = "Re:ZERO Season 4 - Episode 70", url = "https://example.invalid/70.m3u8")
        assertTrue(correct.matchesRequestedAnimeEpisode(scraper, 4, 4, 70, entryEpisode = 4))
        assertFalse(wrong.matchesRequestedAnimeEpisode(scraper, 4, 4, 70, entryEpisode = 4))
    }

    @Test fun reportsWhenProviderResultsAreFilteredAsTheWrongEpisode() {
        val scraper = animeScraper("season-local")
        val results = listOf(
            PluginRuntimeResult(title = "Series S2E2", url = "https://example.invalid/s2e2.m3u8"),
            PluginRuntimeResult(title = "Series S3E1", url = "https://example.invalid/s3e1.m3u8"),
        )

        val filtered = filterPluginEpisodeResults(
            results = results,
            scraper = scraper,
            isAnime = true,
            season = 2,
            episode = 1,
            absoluteEpisode = 91,
        )

        assertTrue(filtered.matched.isEmpty())
        assertEquals(2, filtered.rejectedCount)
        assertEquals(
            "Provider returned 2 stream result(s), but none matched S2E1.",
            filtered.failureMessage(season = 2, episode = 1),
        )
    }

    @Test fun doesNotReportAnEpisodeFailureWhenAResultMatchesOrIsUnnumbered() {
        val scraper = animeScraper("season-local")
        val matching = PluginRuntimeResult(title = "Series S2E1", url = "https://example.invalid/matching.m3u8")
        val unnumbered = PluginRuntimeResult(title = "Series 1080p", url = "https://example.invalid/unnumbered.m3u8")

        listOf(matching, unnumbered).forEach { result ->
            val filtered = filterPluginEpisodeResults(
                results = listOf(result),
                scraper = scraper,
                isAnime = true,
                season = 2,
                episode = 1,
                absoluteEpisode = 91,
            )

            assertEquals(listOf(result), filtered.matched)
            assertEquals(null, filtered.failureMessage(season = 2, episode = 1))
        }
    }

    @Test fun reportsAnExplicitNoStreamsResultInsteadOfLeavingProviderStatusBlank() {
        val filtered = filterPluginEpisodeResults(
            results = emptyList(),
            scraper = animeScraper("season-local"),
            isAnime = true,
            season = 2,
            episode = 1,
            absoluteEpisode = 91,
        )

        assertEquals(emptyList(), filtered.matched)
        assertEquals(0, filtered.rejectedCount)
        assertEquals(
            "Provider returned no streams for this title/episode.",
            filtered.failureMessage(season = 2, episode = 1),
        )
    }

    @Test fun addonAnimeResultsAcceptSeasonLocalOrVerifiedUnqualifiedAbsoluteEpisodeLabels() {
        val seasonLocal = StreamItem(name = "Series S2E1 - Return", url = "https://example.invalid/local.m3u8", addonName = "Test", addonId = "test")
        val absoluteSeason = StreamItem(name = "Series S1E91 - Return", url = "https://example.invalid/absolute.m3u8", addonName = "Test", addonId = "test")
        val absoluteEpisode = StreamItem(name = "Series Episode 91", url = "https://example.invalid/absolute-episode.m3u8", addonName = "Test", addonId = "test")

        assertTrue(seasonLocal.matchesRequestedAnimeEpisode(season = 2, episode = 1, absoluteEpisode = 91, numbering = "season-local"))
        assertFalse(absoluteSeason.matchesRequestedAnimeEpisode(season = 2, episode = 1, absoluteEpisode = 91))
        assertTrue(absoluteEpisode.matchesRequestedAnimeEpisode(season = 2, episode = 1, absoluteEpisode = 91, numbering = "absolute"))
    }

    @Test fun addonAnimeResultsRejectExplicitWrongEpisodesAndUnverifiedAbsoluteCoordinates() {
        val wrongSeason = StreamItem(name = "Series S3E1", url = "https://example.invalid/wrong-season.m3u8", addonName = "Test", addonId = "test")
        val wrongEpisode = StreamItem(name = "Series S2E2", url = "https://example.invalid/wrong-episode.m3u8", addonName = "Test", addonId = "test")
        val unverifiedAbsolute = StreamItem(name = "Series S1E91", url = "https://example.invalid/unverified.m3u8", addonName = "Test", addonId = "test")

        assertFalse(wrongSeason.matchesRequestedAnimeEpisode(season = 2, episode = 1, absoluteEpisode = 91))
        assertFalse(wrongEpisode.matchesRequestedAnimeEpisode(season = 2, episode = 1, absoluteEpisode = 91))
        assertFalse(unverifiedAbsolute.matchesRequestedAnimeEpisode(season = 2, episode = 1, absoluteEpisode = null))
    }

    @Test fun addonAnimeResultsRejectAmbiguousEpisodeOnlyLabelsForLaterSeasons() {
        val ambiguous = StreamItem(name = "Series Episode 1", url = "https://example.invalid/ambiguous.m3u8", addonName = "Test", addonId = "test")
        val verifiedFlat = StreamItem(name = "Series Episode 91", url = "https://example.invalid/flat.m3u8", addonName = "Test", addonId = "test")

        assertFalse(ambiguous.matchesRequestedAnimeEpisode(season = 2, episode = 1, absoluteEpisode = 91))
        assertTrue(verifiedFlat.matchesRequestedAnimeEpisode(season = 2, episode = 1, absoluteEpisode = 91))
        assertTrue(ambiguous.matchesRequestedAnimeEpisode(season = 2, episode = 1, absoluteEpisode = 91, numbering = "season-local"))
        assertFalse(ambiguous.matchesRequestedAnimeEpisode(season = 2, episode = 1, absoluteEpisode = 91, numbering = "absolute"))
    }

    @Test fun addonAnimeResultsAcceptProviderQualifiedAbsoluteCoordinatesWhenDeclared() {
        val flat = StreamItem(name = "Series S1E91", url = "https://example.invalid/flat-season.m3u8", addonName = "Test", addonId = "test")

        assertTrue(flat.matchesRequestedAnimeEpisode(season = 2, episode = 1, absoluteEpisode = 91, numbering = "absolute"))
        assertFalse(flat.matchesRequestedAnimeEpisode(season = 2, episode = 1, absoluteEpisode = 91, numbering = "season-local"))
    }

    @Test fun addonAnimeResultsKeepUnnumberedLinksWhenMetadataCannotDisambiguateThem() {
        val unnumbered = StreamItem(name = "Series • Multi-audio • 1080p", url = "https://example.invalid/unnumbered.m3u8", addonName = "Test", addonId = "test")

        assertTrue(unnumbered.matchesRequestedAnimeEpisode(season = 2, episode = 1, absoluteEpisode = null))
    }

    @Test fun addonAnimeResultsDoNotGuessEpisodeOnlyLabelsForLaterSeasonsWithoutCrosswalk() {
        val explicitSeason = StreamItem(name = "Series S2E1", url = "https://example.invalid/season-local.m3u8", addonName = "Test", addonId = "test")
        val ambiguousEpisode = StreamItem(name = "Series Episode 1", url = "https://example.invalid/ambiguous.m3u8", addonName = "Test", addonId = "test")

        assertTrue(explicitSeason.matchesRequestedAnimeEpisode(season = 2, episode = 1, absoluteEpisode = null))
        assertFalse(ambiguousEpisode.matchesRequestedAnimeEpisode(season = 2, episode = 1, absoluteEpisode = null))
    }
}
