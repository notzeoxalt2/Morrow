package com.nuvio.app.features.streams

import co.touchlab.kermit.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

internal const val OPTIONAL_STREAM_METADATA_TIMEOUT_MS = 2_500L

/**
 * AniList installment / absolute-episode crosswalks need an AniList search plus
 * several ani.zip lookups. 2.5 s was routinely too short, so every season-2+
 * anime adapter was skipped with "Could not match this episode". Only adapters
 * that need the mapping wait for it; all other providers start immediately.
 */
internal const val ANIME_MAPPING_LOOKUP_TIMEOUT_MS = 9_000L

private val optionalMetadataLog = Logger.withTag("OptionalStreamMetadata")

/**
 * Metadata used to refine a stream request is optional. A failed AniList/TMDb
 * crosswalk must not cancel the parent stream lookup and leave every provider
 * stuck in its loading state. Cancellation still propagates so stale requests
 * stop promptly when the user changes episode or leaves the screen.
 */
internal suspend fun <T> resolveOptionalStreamMetadata(
    label: String,
    timeoutMillis: Long? = null,
    resolve: suspend () -> T?,
): T? = try {
    if (timeoutMillis == null) resolve() else withTimeoutOrNull(timeoutMillis) { resolve() }
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (error: Exception) {
    optionalMetadataLog.w(error) { "Optional stream metadata unavailable: $label" }
    null
}

/**
 * Try a season-local provider request before waiting for an optional whole-series
 * episode crosswalk. Offset catalogs can then retry with the verified number,
 * while ordinary season-local catalogs return without paying the metadata wait.
 */
internal data class OptionalEpisodeHintResult<T>(
    val value: T,
    val episodeHint: Int?,
)

internal suspend fun <T> lookupWithOptionalEpisodeHint(
    initialEpisodeHint: Int?,
    hintIsOptional: Boolean,
    resolveEpisodeHint: suspend () -> Int?,
    lookup: suspend (episodeHint: Int?) -> T,
    hasExactMatch: (T) -> Boolean,
): OptionalEpisodeHintResult<T> {
    val first = lookup(initialEpisodeHint)
    if (!hintIsOptional || initialEpisodeHint != null || hasExactMatch(first)) {
        return OptionalEpisodeHintResult(first, initialEpisodeHint)
    }

    val resolvedHint = resolveEpisodeHint()?.takeIf { it > 0 }
        ?: return OptionalEpisodeHintResult(first, initialEpisodeHint)
    if (resolvedHint == initialEpisodeHint) return OptionalEpisodeHintResult(first, initialEpisodeHint)

    return OptionalEpisodeHintResult(lookup(resolvedHint), resolvedHint)
}
