package com.nuvio.app.features.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlayerLanguagePreferencesTest {
    @Test
    fun normalizesLanguageNamesAndLocaleSeparators() {
        assertEquals("hi", normalizeLanguageCode("Hindi"))
        assertEquals("pt-br", normalizeLanguageCode("Portuguese (Brazil)"))
        assertEquals("en-us", normalizeLanguageCode("en_US"))
        assertNull(normalizeLanguageCode("  "))
    }
}
