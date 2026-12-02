package com.nuvio.app.features.streams

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import com.nuvio.app.features.addons.AddonManifest
import com.nuvio.app.features.addons.AddonResource
import com.nuvio.app.features.addons.ManagedAddon
import com.nuvio.app.features.plugins.PluginScraper

class StreamSourceCacheScopeTest {
    @Test
    fun `scope is stable regardless of provider ordering`() {
        val alpha = addon("alpha", version = "1")
        val beta = addon("beta", version = "2")

        assertEquals(
            streamSourceCacheScope(1, listOf(alpha, beta), emptyList()),
            streamSourceCacheScope(1, listOf(beta, alpha), emptyList()),
        )
    }

    @Test
    fun `scope changes with profile provider version or route contract`() {
        val source = addon("catalog", version = "1", types = listOf("anime"))
        val base = streamSourceCacheScope(1, listOf(source), emptyList())

        assertNotEquals(base, streamSourceCacheScope(2, listOf(source), emptyList()))
        assertNotEquals(base, streamSourceCacheScope(1, listOf(addon("catalog", "2", listOf("anime"))), emptyList()))
        assertNotEquals(base, streamSourceCacheScope(1, listOf(addon("catalog", "1", listOf("movie"))), emptyList()))
    }

    @Test
    fun `disabled providers do not affect scope`() {
        val source = addon("active", version = "1", types = listOf("series"))
        val disabled = addon("inactive", version = "9", types = listOf("anime")).copy(enabled = false)

        assertEquals(
            streamSourceCacheScope(1, listOf(source), emptyList()),
            streamSourceCacheScope(1, listOf(source, disabled), emptyList()),
        )
    }

    @Test
    fun `cached episode streams are isolated by source configuration`() {
        val videoId = "cache-scope-regression-${Random.nextLong()}"
        val scopeA = streamSourceCacheScope(1, listOf(addon("one", "1", listOf("anime"))), emptyList())
        val scopeB = streamSourceCacheScope(1, listOf(addon("two", "1", listOf("anime"))), emptyList())
        val group = AddonStreamGroup(
            addonName = "Provider One",
            addonId = "provider-one",
            streams = listOf(
                StreamItem(
                    name = "Episode stream",
                    url = "https://example.invalid/$videoId.m3u8",
                    addonName = "Provider One",
                    addonId = "provider-one",
                ),
            ),
        )

        StreamSessionCache.put(
            type = "anime",
            videoId = videoId,
            season = 2,
            episode = 12,
            groups = listOf(group),
            isComplete = true,
            sourceScope = scopeA,
        )

        assertNotNull(StreamSessionCache.get("anime", videoId, 2, 12, sourceScope = scopeA))
        assertNull(StreamSessionCache.get("anime", videoId, 2, 12, sourceScope = scopeB))
    }

    @Test
    fun `cache merge keeps distinct server variants that share a media URL`() {
        val videoId = "same-url-variants-${Random.nextLong()}"
        val url = "https://example.invalid/$videoId.m3u8"
        val subtitle = StreamItem(
            name = "ZokoAnime [SUB]",
            url = url,
            addonName = "HiAnime",
            addonId = "hianime",
        )
        val dub = subtitle.copy(name = "ZokoAnime [DUB]")

        fun put(stream: StreamItem) {
            StreamSessionCache.put(
                type = "anime",
                videoId = videoId,
                season = 1,
                episode = 1,
                groups = listOf(
                    AddonStreamGroup(
                        addonName = "HiAnime",
                        addonId = "hianime",
                        streams = listOf(stream),
                    ),
                ),
                sourceScope = "same-url-variants",
            )
        }

        put(subtitle)
        put(dub)
        put(subtitle)

        val streams = StreamSessionCache.get(
            type = "anime",
            videoId = videoId,
            season = 1,
            episode = 1,
            sourceScope = "same-url-variants",
        )!!.single().streams
        assertEquals(listOf("ZokoAnime [SUB]", "ZokoAnime [DUB]"), streams.map { it.name })
    }

    @Test
    fun `enabled plugin versions and contracts affect scope`() {
        val base = streamSourceCacheScope(1, emptyList(), listOf(scraper(version = "1", numbering = "absolute")))
        val updated = streamSourceCacheScope(1, emptyList(), listOf(scraper(version = "2", numbering = "absolute")))
        val changedNumbering = streamSourceCacheScope(1, emptyList(), listOf(scraper(version = "1", numbering = "season-local")))
        val disabled = streamSourceCacheScope(1, emptyList(), listOf(scraper(version = "1", numbering = "absolute").copy(enabled = false)))

        assertNotEquals(base, updated)
        assertNotEquals(base, changedNumbering)
        assertNotEquals(base, streamSourceCacheScope(1, emptyList(), listOf(scraper("1", "absolute").copy(code = "changed"))))
        assertEquals(streamSourceCacheScope(1, emptyList(), emptyList()), disabled)
    }

    private fun addon(
        id: String,
        version: String,
        types: List<String> = listOf("anime"),
    ): ManagedAddon = ManagedAddon(
        manifestUrl = "https://example.invalid/$id/manifest.json",
        manifest = AddonManifest(
            id = id,
            name = id,
            description = "test fixture",
            version = version,
            resources = listOf(AddonResource(name = "stream", types = types)),
            types = types,
            transportUrl = "https://example.invalid/$id/",
        ),
    )

    private fun scraper(version: String, numbering: String): PluginScraper = PluginScraper(
        id = "provider-one",
        repositoryUrl = "https://example.invalid/plugins.json",
        name = "Provider One",
        description = "test fixture",
        version = version,
        filename = "provider.js",
        supportedTypes = listOf("anime"),
        enabled = true,
        manifestEnabled = true,
        animeEpisodeNumbering = numbering,
        code = "",
    )
}
