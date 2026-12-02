package com.nuvio.app.features.streams

import com.nuvio.app.features.addons.AddonManifest
import com.nuvio.app.features.addons.AddonResource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AddonStreamRequestTypesTest {
    @Test
    fun `anime series requests anime and declared series routes with the correct IDs`() {
        val addon = addon(
            resources = listOf(
                AddonResource("stream", listOf("anime"), listOf("anilist:")),
                AddonResource("stream", listOf("series"), listOf("tt")),
                AddonResource("stream", listOf("movie"), listOf("tt")),
            ),
        )

        val requests = addon.streamRequests(
            type = "anime",
            videoId = "anilist:21:4:7",
            animeLookupId = "anilist:21",
            mediaLookupId = "tt12345",
            season = 4,
            episode = 7,
            animeIsSeries = true,
        )

        assertEquals(
            listOf(
                AddonStreamRequest("anime", "anilist:21:4:7"),
                AddonStreamRequest("series", "tt12345:4:7"),
            ),
            requests,
        )
    }

    @Test
    fun `anime film uses anime and movie routes but not series routes`() {
        val addon = addon(
            resources = listOf(
                AddonResource("stream", listOf("anime"), listOf("mal:")),
                AddonResource("stream", listOf("series"), listOf("tt")),
                AddonResource("stream", listOf("movie"), listOf("tt")),
            ),
        )

        val requests = addon.streamRequests(
            type = "anime",
            videoId = "mal:801",
            animeLookupId = "mal:801",
            mediaLookupId = "tt67890",
            animeIsSeries = false,
        )

        assertEquals(
            listOf(
                AddonStreamRequest("anime", "mal:801"),
                AddonStreamRequest("movie", "tt67890"),
            ),
            requests,
        )
    }

    @Test
    fun `anime addon can explicitly request verified absolute episode numbering`() {
        val addon = addon(
            resources = listOf(AddonResource("stream", listOf("anime"), listOf("anilist:"))),
        )

        assertEquals(
            listOf(AddonStreamRequest("anime", "anilist:21:1:54")),
            addon.streamRequests(
                type = "anime",
                videoId = "anilist:21:3:6",
                animeLookupId = "anilist:21",
                season = 3,
                episode = 6,
                absoluteAnimeEpisode = 54,
                animeEpisodeNumbering = "absolute",
                animeIsSeries = true,
            ),
        )
    }

    @Test
    fun `declared series route token is preserved and episode suffix is retained`() {
        val addon = addon(
            resources = listOf(AddonResource("stream", listOf("series"), listOf("tmdb:"))),
        )

        assertEquals(
            listOf(AddonStreamRequest("series", "tmdb:101:2:9")),
            addon.streamRequests(
                type = "tv",
                videoId = "tmdb:101:2:9",
                mediaLookupId = "tmdb:101",
                season = 2,
                episode = 9,
            ),
        )
    }

    @Test
    fun `resource prefixes choose matching ID namespaces and reject guesses`() {
        val addon = addon(
            resources = listOf(
                AddonResource("stream", listOf("anime"), listOf("anilist:")),
                AddonResource("stream", listOf("tv"), listOf("imdb:")),
                AddonResource("stream", listOf("movie"), listOf("tmdb:")),
            ),
        )

        val seriesRequests = addon.streamRequests(
            type = "anime",
            videoId = "anilist:21:2:3",
            animeLookupId = "anilist:21",
            mediaLookupId = "tt76543",
            season = 2,
            episode = 3,
            animeIsSeries = true,
        )
        assertEquals(
            listOf(
                AddonStreamRequest("anime", "anilist:21:2:3"),
                AddonStreamRequest("tv", "imdb:tt76543:2:3"),
            ),
            seriesRequests,
        )

        assertEquals(
            listOf(AddonStreamRequest("anime", "anilist:21")),
            addon.streamRequests(
                type = "anime",
                videoId = "anilist:21",
                animeLookupId = "anilist:21",
                animeIsSeries = false,
            ),
        )
    }

    @Test
    fun `media routes receive whichever declared TMDB or IMDb namespace is available`() {
        val addon = addon(
            resources = listOf(
                AddonResource("stream", listOf("tv"), listOf("imdb:")),
                AddonResource("stream", listOf("movie"), listOf("tmdb:")),
            ),
        )

        assertEquals(
            listOf(AddonStreamRequest("tv", "imdb:tt12345:2:4")),
            addon.streamRequests(
                type = "tv",
                videoId = "tmdb:89:2:4",
                mediaLookupId = "tmdb:89",
                mediaAlternateLookupIds = listOf("tt12345"),
                season = 2,
                episode = 4,
            ),
        )
        assertEquals(
            listOf(AddonStreamRequest("movie", "tmdb:89")),
            addon.streamRequests(
                type = "movie",
                videoId = "tmdb:89",
                mediaLookupId = "tmdb:89",
                mediaAlternateLookupIds = listOf("tt12345"),
            ),
        )
    }

    @Test
    fun `legacy type aliases are normalized only for applicability`() {
        val addon = addon(
            resources = listOf(
                AddonResource("stream", listOf("TV_Show"), listOf("tmdb:")),
                AddonResource("stream", listOf("feature-film"), listOf("imdb:")),
            ),
        )

        assertEquals(
            listOf(AddonStreamRequest("TV_Show", "tmdb:123:1:2")),
            addon.streamRequests("series", "tmdb:123:1:2", mediaLookupId = "tmdb:123", season = 1, episode = 2),
        )
        assertEquals(
            listOf(AddonStreamRequest("feature-film", "imdb:tt123")),
            addon.streamRequests("movie", "tt123", mediaLookupId = "tt123"),
        )
    }

    @Test
    fun `media ID lookup prefers IMDb when metadata parent is anime namespaced`() {
        assertEquals("tt12345", mediaProviderLookupId("anilist:21:2:7", "anilist:21", "tt12345"))
        assertEquals("imdb:tt12345", mediaProviderLookupId("anilist:21", "anilist:21", "imdb:tt12345"))
        assertEquals("tmdb:89", mediaProviderLookupId("tmdb:89:3:1", "tmdb:89", null))
        assertNull(mediaProviderLookupId("anilist:21", "anilist:21", null))
    }

    @Test
    fun `media ID lookup prefers numeric TMDB parent over available IMDb metadata`() {
        assertEquals("tmdb:89", mediaProviderLookupId("tmdb:89:3:1", "tmdb:89", "tt12345"))
        assertEquals("tmdb:89", mediaProviderLookupId("TMDB:89:3:1", "TMDB:89", "tt12345"))
        assertEquals("89", mediaProviderLookupId("89:3:1", "89", "tt12345"))
    }

    @Test
    fun `failed advertised routes are retained when other routes return no streams`() {
        val result = combineStreamRouteResults(
            listOf(
                AddonStreamRequest("anime", "anilist:1") to Result.success(emptyList()),
                AddonStreamRequest("series", "tt123:2:3") to Result.failure(IllegalStateException("HTTP 503")),
            ),
        )

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("series route (tt123:2:3): HTTP 503"))
    }

    @Test
    fun `successful streams survive failures from other advertised routes`() {
        val stream = StreamItem(
            name = "Example",
            url = "https://media.example/video.m3u8",
            addonName = "Test addon",
            addonId = "test.addon",
        )
        val result = combineStreamRouteResults(
            listOf(
                AddonStreamRequest("anime", "anilist:1") to Result.success(listOf(stream)),
                AddonStreamRequest("tv", "tt123:2:3") to Result.failure(IllegalStateException("HTTP 503")),
            ),
        )

        assertEquals(listOf(stream), result.getOrThrow())
        assertFalse(result.isFailure)
    }

    @Test
    fun `successful empty routes remain a no streams result`() {
        val result = combineStreamRouteResults(
            listOf(
                AddonStreamRequest("anime", "anilist:1") to Result.success(emptyList()),
                AddonStreamRequest("tv", "tt123:2:3") to Result.success(emptyList()),
            ),
        )

        assertTrue(result.isSuccess)
        assertEquals(emptyList(), result.getOrThrow())
    }

    private fun addon(resources: List<AddonResource>) = AddonManifest(
        id = "test.addon",
        name = "Test addon",
        description = "",
        version = "1",
        resources = resources,
        types = emptyList(),
        transportUrl = "https://addon.example/manifest.json",
    )
}
