package com.nuvio.app.features.streams

import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertNull

class OptionalStreamMetadataLookupTest {
    @Test
    fun missingEpisodeCrosswalkCannotWaitForever() = runTest {
        val result = resolveOptionalStreamMetadata(
            label = "AniList entry S4E3",
            timeoutMillis = 250L,
        ) {
            delay(5_000L)
            42
        }

        assertNull(result)
    }
}
