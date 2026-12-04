package com.nuvio.app.features.streams

import com.nuvio.app.features.addons.rawBodyByteCap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProviderSpeedAndSeekTest {
    private val eightMb = 8 * 1024 * 1024

    @Test
    fun linkChecksStopReadingVideoBodiesEarly() {
        assertEquals(64 * 1024, rawBodyByteCap("video/mkv", eightMb))
        assertEquals(64 * 1024, rawBodyByteCap("video/mp4; charset=binary", eightMb))
        assertEquals(256 * 1024, rawBodyByteCap("application/octet-stream", eightMb))
        assertEquals(1000, rawBodyByteCap("video/mp4", 1000))
    }

    @Test
    fun pagesAndPlaylistsComeThroughWhole() {
        assertEquals(eightMb, rawBodyByteCap("text/html; charset=utf-8", eightMb))
        assertEquals(eightMb, rawBodyByteCap("application/json", eightMb))
        assertEquals(eightMb, rawBodyByteCap("application/vnd.apple.mpegurl", eightMb))
        assertEquals(eightMb, rawBodyByteCap("application/dash+xml", eightMb))
        assertEquals(eightMb, rawBodyByteCap(null, eightMb))
    }

    @Test
    fun onlyLinksThatReallyCantSeekAreCalledNoSeek() {
        assertTrue(isKnownUnseekableUrl("https://video-downloads.googleusercontent.com/ADGPM2abc"))
        assertTrue(isKnownUnseekableUrl("https://sun1.warmsquare.top/files/movie.mkv"))
        assertFalse(isKnownUnseekableUrl("https://sun1.warmsquare.top/hls/master.m3u8?t=1"))
        assertFalse(isKnownUnseekableUrl("https://files.example.workers.dev/abc/movie.mkv"))
    }
}
