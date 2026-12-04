package com.nuvio.app.features.downloads

import com.nuvio.app.features.streams.StreamItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class DownloadPickerRulesTest {
    private fun stream(url: String, description: String? = null, name: String = "P") = StreamItem(
        name = name,
        url = url,
        description = description,
        addonName = "Provider",
        addonId = "plugin:test",
    )

    @Test
    fun `speeds and tiny sizes are not file sizes`() {
        assertNull(parseSizeBytes("0.18 MB/s"))
        assertNull(parseSizeBytes("subs 45 KB"))
        assertEquals((1.4 * 1024 * 1024 * 1024).toLong(), parseSizeBytes("speed 2 MB/s · 1.4 GB"))
        assertEquals(700L * 1024 * 1024, parseSizeBytes("700 MB"))
    }

    @Test
    fun `playlists are left out and files are kept`() {
        assertNull(stream("https://cdn.test/master.m3u8", "1080p 2.1 GB").toDownloadOption())
        assertNull(stream("https://player.test/embed/123").toDownloadOption())
        assertNotNull(stream("https://cdn.test/Movie.1080p.mkv").toDownloadOption())
        assertNotNull(stream("https://cdn.test/get?id=1", "720p · 900 MB").toDownloadOption())
    }

    @Test
    fun `smallest file comes first, unknown sizes last`() {
        val options = listOf(
            stream("https://a.test/big.mkv", "2160p 14 GB"),
            stream("https://a.test/nosize.mp4", "1080p"),
            stream("https://a.test/small.mkv", "480p 450 MB"),
            stream("https://a.test/mid.mkv", "1080p 1.8 GB"),
        ).mapNotNull { it.toDownloadOption() }.sortedForDownload()
        assertEquals(listOf(480, 1080, 2160, 1080), options.map { it.qualityP })
        assertNull(options.last().sizeBytes)
    }
}
