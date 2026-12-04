package com.nuvio.app.features.tmdb

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TmdbImageUrlsTest {

    @Test
    fun `w1280 tmdb image uses original size`() {
        assertEquals(
            "https://image.tmdb.org/t/p/original/backdrop.jpg?language=en",
            originalTmdbImageUrl("https://image.tmdb.org/t/p/w1280/backdrop.jpg?language=en"),
        )
    }

    @Test
    fun `smaller tmdb backdrops are upgraded to original`() {
        assertEquals(
            "https://image.tmdb.org/t/p/original/backdrop.jpg",
            originalTmdbImageUrl("https://image.tmdb.org/t/p/w780/backdrop.jpg"),
        )
    }

    @Test
    fun `metahub backgrounds are upgraded to the same textless image in 4K`() {
        assertEquals(
            "https://images.metahub.space/background/large/tt0111161/img",
            originalTmdbImageUrl("https://images.metahub.space/background/medium/tt0111161/img"),
        )
    }

    @Test
    fun `non tmdb urls remain unchanged`() {
        val imageUrl = "https://example.com/t/p/w1280/backdrop.jpg"

        assertEquals(imageUrl, originalTmdbImageUrl(imageUrl))
    }

    @Test
    fun `null image url remains null`() {
        assertNull(originalTmdbImageUrl(null))
    }

    @Test
    fun `mobile backdrop uses phone sized tmdb image`() {
        assertEquals(
            "https://image.tmdb.org/t/p/w780/backdrop.jpg?language=en",
            mobileTmdbBackdropUrl("https://image.tmdb.org/t/p/w1280/backdrop.jpg?language=en"),
        )
    }

    @Test
    fun `mobile backdrop leaves other image hosts alone`() {
        val imageUrl = "https://images.example/backdrop.jpg"
        assertEquals(imageUrl, mobileTmdbBackdropUrl(imageUrl))
    }
}
