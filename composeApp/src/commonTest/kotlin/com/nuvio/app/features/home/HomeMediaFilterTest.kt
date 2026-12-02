package com.nuvio.app.features.home

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HomeMediaFilterTest {
    @Test
    fun `tv shows include series tv show and anime types`() {
        listOf("series", "tv", "show", "anime").forEach { type ->
            assertTrue(HomeMediaFilter.TvShows.matchesContentType(type))
        }
        assertFalse(HomeMediaFilter.TvShows.matchesContentType("movie"))
    }

    @Test
    fun `movies include movie and film types`() {
        assertTrue(HomeMediaFilter.Movies.matchesContentType("movie"))
        assertTrue(HomeMediaFilter.Movies.matchesContentType("film"))
        assertFalse(HomeMediaFilter.Movies.matchesContentType("series"))
    }

    @Test
    fun `all filter accepts every type`() {
        assertTrue(HomeMediaFilter.All.matchesContentType("series"))
        assertTrue(HomeMediaFilter.All.matchesContentType("movie"))
    }
}
