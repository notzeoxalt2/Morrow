package com.nuvio.app.features.player.skip

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlayerNextEpisodeRulesTest {
    @Test
    fun recognizesNormalizedCreditsMarkerForNextEpisodePrompt() {
        val interval = SkipInterval(1_200.0, 1_260.0, " Credits ", "animeskip")

        assertTrue(
            PlayerNextEpisodeRules.shouldShowNextEpisodeCard(
                positionMs = 1_200_000L,
                durationMs = 1_300_000L,
                skipIntervals = listOf(interval),
                thresholdMode = NextEpisodeThresholdMode.MINUTES_BEFORE_END,
                thresholdPercent = 97f,
                thresholdMinutesBeforeEnd = 1f,
            ),
        )
    }

    @Test
    fun ignoresOutroMarkersOutsideCurrentVideoDuration() {
        val mismatchedCutOutro = SkipInterval(1_200.0, 1_400.0, "ed", "aniskip")

        assertFalse(
            PlayerNextEpisodeRules.shouldShowNextEpisodeCard(
                positionMs = 1_250_000L,
                durationMs = 1_300_000L,
                skipIntervals = listOf(mismatchedCutOutro),
                thresholdMode = NextEpisodeThresholdMode.MINUTES_BEFORE_END,
                thresholdPercent = 97f,
                thresholdMinutesBeforeEnd = 0.5f,
            ),
        )
    }
}
