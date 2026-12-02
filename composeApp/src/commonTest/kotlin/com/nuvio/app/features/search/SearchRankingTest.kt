package com.nuvio.app.features.search

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import com.nuvio.app.features.home.MetaPreview

class SearchRankingTest {
    @Test fun exactTitlePrecedesSequelsAndPartialMatches() {
        assertEquals(listOf("Naruto", "Naruto Shippuden", "Boruto: Naruto Next Generations"),
            rankSearchResults(listOf("Boruto: Naruto Next Generations", "Naruto Shippuden", "Naruto"), "naruto") { it })
    }
    @Test fun punctuationDoesNotHideExactMatch() {
        assertEquals("One-Piece", rankSearchResults(listOf("One Piece Film: Red", "One-Piece"), "one piece") { it }.first())
    }
    @Test fun preservesOrderForEqualMatchesAndFiltersUnrelatedResults() {
        val items = listOf("Bleach", "Death Note", "進撃の巨人")
        assertEquals(emptyList(), rankSearchResults(items, "Naruto") { it })
        assertEquals("進撃の巨人", rankSearchResults(items, "進撃の巨人") { it }.first())
    }

    @Test fun matchesJoinedAndSeparatedTitleWords() {
        assertEquals(
            listOf("Re:Zero − Starting Life in Another World"),
            rankSearchResults(
                listOf("Caddo Lake", "Re:Zero − Starting Life in Another World"),
                "ReZero",
            ) { it },
        )
    }

    @Test fun multiWordQueryDoesNotKeepTitlesThatOnlyShareOneWord() {
        assertEquals(
            listOf("Naruto Shippuden"),
            rankSearchResults(
                listOf("Naruto hichō", "Boruto: Naruto Next Generations", "Naruto Shippuden"),
                "naruto shippuden",
            ) { it },
        )
    }

    @Test fun searchCardsNeedPosterOrBackdropArtwork() {
        assertFalse(MetaPreview(id = "1", type = "movie", name = "Blank result").hasSearchArtwork())
        assertTrue(MetaPreview(id = "2", type = "movie", name = "Poster result", poster = "poster.jpg").hasSearchArtwork())
        assertTrue(MetaPreview(id = "3", type = "movie", name = "Backdrop result", banner = "backdrop.jpg").hasSearchArtwork())
    }
}
