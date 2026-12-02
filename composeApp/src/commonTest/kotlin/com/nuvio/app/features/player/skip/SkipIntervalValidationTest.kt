package com.nuvio.app.features.player.skip

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SkipIntervalValidationTest {
    @Test
    fun animeSkipOnlyOffersSegmentsWithARealFollowingEndMarker() {
        val intervals = animeSkipIntervals(
            listOf(timestamp(90.0, "Episode"), timestamp(0.0, "Intro"), timestamp(1200.0, "Credits")),
        )

        assertEquals(listOf(SkipInterval(0.0, 90.0, "op", "animeskip")), intervals)
    }

    @Test
    fun invalidBoundsCannotBecomeASeekTarget() {
        assertTrue(SkipInterval(0.0, 90.0, "op", "test").hasUsableBounds())
        assertFalse(SkipInterval(-1.0, 90.0, "op", "test").hasUsableBounds())
        assertFalse(SkipInterval(90.0, 90.0, "op", "test").hasUsableBounds())
        assertFalse(SkipInterval(0.0, Double.POSITIVE_INFINITY, "op", "test").hasUsableBounds())
        assertFalse(SkipInterval(0.0, Double.MAX_VALUE, "op", "test").hasUsableBounds())
        assertFalse(SkipInterval(Double.NaN, 90.0, "op", "test").hasUsableBounds())
    }

    @Test
    fun mismatchedReleaseDurationDoesNotOfferAnInvalidSeek() {
        val intro = SkipInterval(28.783, 118.783, "op", "aniskip")
        val mismatchedOutro = SkipInterval(1387.996, 1500.0, "ed", "aniskip")
        assertFalse(intro.fitsPlaybackDuration(0L))
        assertTrue(intro.fitsPlaybackDuration(1_435_000L))
        assertFalse(mismatchedOutro.fitsPlaybackDuration(1_435_000L))
        assertTrue(mismatchedOutro.fitsPlaybackDuration(1_500_000L))
        assertFalse(SkipInterval(10.0, Double.POSITIVE_INFINITY, "op", "test").fitsPlaybackDuration(90_000L))
    }

    @Test
    fun duplicateMarkersDoNotCreateZeroLengthIntervals() {
        val intervals = animeSkipIntervals(
            listOf(timestamp(0.0, "Intro"), timestamp(0.0, "Episode")),
        )
        assertTrue(intervals.isEmpty())
    }

    @Test
    fun invalidHigherPriorityIntervalDoesNotHideValidFallback() {
        val malformed = SkipInterval(0.0, Double.MAX_VALUE, "intro", "first")
        val valid = SkipInterval(5.0, 95.0, "op", "second")

        assertEquals(listOf(valid), SkipIntroRepository.mergeByPriority(listOf(malformed), listOf(valid)))
    }

    private fun timestamp(at: Double, name: String) =
        AnimeSkipTimestamp(at = at, type = AnimeSkipTimestampType(name = name))
}
