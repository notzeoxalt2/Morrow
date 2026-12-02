package com.nuvio.app.features.player.skip

import com.nuvio.app.features.anime.AnimeEpisodeClassification
import com.nuvio.app.features.anime.AnimeMetadataService
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LiveEpisodeMetadataTest {
    @Test
    fun `Naruto recap and One Piece intro are read from live metadata services`() = runBlocking {
        assumeTrue("Live metadata check is opt-in", System.getenv("MORROW_LIVE_EPISODE_METADATA") == "1")
        assertEquals(AnimeEpisodeClassification.Recap, AnimeMetadataService.getEpisodeClassification(20, 26))
        val response = requireNotNull(SkipIntroApi.getAniSkipTimes("21", 1))
        assertTrue(response.found)
        val intro = requireNotNull(response.results?.firstOrNull { it.skipType == "op" })
        val interval = SkipInterval(intro.interval.startTime, intro.interval.endTime, intro.skipType, "aniskip")
        assertTrue(interval.fitsPlaybackDuration(1_435_000L))
        println("LIVE-METADATA Naruto E26=recap; One Piece E1 intro=${interval.startTime}-${interval.endTime}")
    }
}
