package com.nuvio.app.features.streams

import kotlin.test.Test
import kotlin.test.assertEquals

class ProviderFailureSummaryTest {
    @Test
    fun `interrupted provider loads settle without hiding partial streams`() {
        val state = StreamsUiState(
            isAnyLoading = true,
            groups = listOf(
                AddonStreamGroup(
                    addonName = "MovieBox",
                    addonId = "moviebox",
                    streams = emptyList(),
                    isLoading = true,
                ),
                AddonStreamGroup(
                    addonName = "4KHDHub",
                    addonId = "4khdhub",
                    streams = listOf(
                        StreamItem(
                            name = "Partial result",
                            url = "https://example.invalid/video.m3u8",
                            addonName = "4KHDHub",
                            addonId = "4khdhub",
                        ),
                    ),
                    isLoading = true,
                ),
            ),
        )

        val settled = state.settleInterruptedProviderLoads()

        assertEquals(false, settled.isAnyLoading)
        assertEquals(listOf(false, false), settled.groups.map { it.isLoading })
        assertEquals("Provider lookup stalled. Retry to check remaining providers.", settled.groups[0].error)
        assertEquals(null, settled.groups[1].error)
        assertEquals(1, settled.groups[1].streams.size)
    }

    @Test
    fun `category empty state keeps provider HTTP failures visible without exposing request URLs`() {
        val group = AddonStreamGroup(
            addonName = "Miruro",
            addonId = "miruro",
            streams = emptyList(),
            error = "Miruro catalog request failed: HTTP 403: https://miruro.cx/api/v1/anime?token=secret",
        )

        assertEquals(
            listOf("Miruro" to "Access denied by the provider (HTTP 403)."),
            listOf(group).providerFailureSummaries(),
        )
    }

    @Test
    fun `episode mapping and rate limit errors use distinct summaries`() {
        assertEquals(
            "This episode could not be matched to the provider's catalog.",
            providerFailureSummary("Could not match this episode to the provider's anime entry."),
        )
        assertEquals(
            "Provider rate limited the request (HTTP 429).",
            providerFailureSummary("Anikage rate limit: HTTP 429"),
        )
    }
}
