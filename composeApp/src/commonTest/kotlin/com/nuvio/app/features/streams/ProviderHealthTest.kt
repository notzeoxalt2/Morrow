package com.nuvio.app.features.streams

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProviderHealthTest {
    @Test
    fun emptyAnswersAndTimeoutsNeverCountAsBlocked() {
        assertFalse(ProviderHealth.looksBlocked(null))
        assertFalse(ProviderHealth.looksBlocked("Provider returned no streams for this title/episode."))
        assertFalse(ProviderHealth.looksBlocked("Provider request timed out."))
        assertFalse(ProviderHealth.looksBlocked("Scraper timed out"))
        assertFalse(ProviderHealth.looksBlocked("HTTP 404 not found for this title"))
    }

    @Test
    fun regionAndCloudflareBlocksCount() {
        assertTrue(ProviderHealth.looksBlocked("HTTP 403 Forbidden"))
        assertTrue(ProviderHealth.looksBlocked("Cloudflare challenge"))
        assertTrue(ProviderHealth.looksBlocked("java.net.UnknownHostException: example.site"))
        assertTrue(ProviderHealth.looksBlocked("Connection refused"))
    }
}
