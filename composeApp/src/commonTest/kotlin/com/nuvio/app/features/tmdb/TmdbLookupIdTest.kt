package com.nuvio.app.features.tmdb

import kotlin.test.Test
import kotlin.test.assertEquals

class TmdbLookupIdTest {
    @Test
    fun `known ID namespaces and episode suffixes preserve the catalog identity`() {
        assertEquals("tt0760437", normalizeTmdbLookupId("imdb:tt0760437:1:1"))
        assertEquals("tt0760437", normalizeTmdbLookupId(" IMDB/tt0760437 "))
        assertEquals("4686", normalizeTmdbLookupId("tmdb:4686:1:1"))
        assertEquals("4686", normalizeTmdbLookupId("TMDB/4686"))
        assertEquals("tt0760437", normalizeTmdbLookupId("tt0760437:1:1"))
    }
}
