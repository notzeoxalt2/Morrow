package com.nuvio.app.features.player.skip

import kotlin.test.Test
import kotlin.test.assertEquals

class IntroDbSegmentMappingTest {
    @Test
    fun mapsIntroDbOutroAndPostCreditsFromCurrentResponseShape() {
        val response = IntroDbSegmentsResponse(
            intro = IntroDbSegment(startSec = 2.5, endSec = 60.0),
            recap = IntroDbSegment(startMs = 61_000, endMs = 90_000),
            outro = IntroDbSegment(startSec = 1_200.0, endSec = 1_300.0),
            postCredits = IntroDbSegment(startMs = 1_400_000, endMs = 1_450_000),
        )

        val intervals = SkipIntroRepository.run { response.toSkipIntervals() }

        assertEquals(listOf("intro", "recap", "outro", "post-credits"), intervals.map { it.type })
        assertEquals(1_200.0, intervals[2].startTime)
        assertEquals(1_300.0, intervals[2].endTime)
        assertEquals(1_400.0, intervals[3].startTime)
        assertEquals(1_450.0, intervals[3].endTime)
    }
}
