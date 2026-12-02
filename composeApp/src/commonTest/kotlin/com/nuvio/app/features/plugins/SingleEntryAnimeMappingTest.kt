package com.nuvio.app.features.plugins

import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaVideo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SingleEntryAnimeMappingTest {
    private fun show(id: String, seasonSizes: List<Int>): MetaDetails = MetaDetails(
        id = id,
        type = "series",
        name = id,
        videos = buildList {
            // Specials must not count towards the straight-through number.
            add(MetaVideo(id = "s0e1", title = "Special", season = 0, episode = 1))
            seasonSizes.forEachIndexed { index, size ->
                for (e in 1..size) add(MetaVideo(id = "s${index + 1}e$e", title = "E$e", season = index + 1, episode = e))
            }
        },
    )

    @Test
    fun narutoSeason3Episode18IsAbsolute122() {
        // TMDB tv:46260 seasons: 52, 52, 54, 62.
        val naruto = show("tmdb:46260", listOf(52, 52, 54, 62))
        assertEquals(122, naruto.tmdbSequentialEpisode(3, 18))
        assertEquals(5, naruto.tmdbSequentialEpisode(1, 5))
    }

    @Test
    fun onePieceLaterSeasonCountsStraightThrough() {
        val seasons = listOf(61, 16, 14, 39, 13, 52, 33, 35, 73)
        val onePiece = show("tmdb:37854", seasons)
        assertEquals(seasons.take(8).sum() + 20, onePiece.tmdbSequentialEpisode(9, 20))
    }

    @Test
    fun unknownEpisodeHasNoNumber() {
        val naruto = show("tmdb:46260", listOf(52, 52, 54, 62))
        assertNull(naruto.tmdbSequentialEpisode(3, 99))
        assertNull(naruto.tmdbSequentialEpisode(0, 1))
    }
}
