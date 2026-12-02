package com.nuvio.app.features.tmdb

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TmdbExternalCategoryTest {
    @Test fun movieWithoutMovieMatchDoesNotUseTvId() {
        assertNull(selectTmdbExternalId("movie", emptyList(), listOf(101)))
    }

    @Test fun seriesWithoutTvMatchDoesNotUseMovieId() {
        assertNull(selectTmdbExternalId("series", listOf(202), emptyList()))
    }

    @Test fun mixedResponseKeepsRequestedCategory() {
        assertEquals(202, selectTmdbExternalId("film", listOf(202), listOf(101)))
        assertEquals(101, selectTmdbExternalId("tvshow", listOf(202), listOf(101)))
    }

    @Test fun invalidIdsAreNeverReturned() {
        assertEquals(303, selectTmdbExternalId("movie", listOf(0, -1, 303), listOf(101)))
        assertNull(selectTmdbExternalId("tv", listOf(202), listOf(0, -1)))
    }
}
