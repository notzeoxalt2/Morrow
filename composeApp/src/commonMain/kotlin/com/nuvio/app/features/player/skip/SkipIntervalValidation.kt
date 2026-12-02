package com.nuvio.app.features.player.skip

/** Keep invalid provider timestamps away from both manual and automatic seeks. */
internal fun SkipInterval.hasUsableBounds(): Boolean =
    startTime.isFinite() && endTime.isFinite() &&
        startTime >= 0.0 && endTime > startTime &&
        endTime <= Long.MAX_VALUE / 1000.0

/** Markers can belong to a different cut of an episode. Require a known duration
 * and reject intervals beyond it rather than seeking into unrelated material. */
internal fun SkipInterval.fitsPlaybackDuration(durationMs: Long): Boolean =
    hasUsableBounds() && durationMs > 0L &&
        startTime * 1000.0 < durationMs.toDouble() &&
        endTime * 1000.0 <= durationMs.toDouble() + 1_000.0

/** Anime-Skip timestamps mark the beginning of a segment; the next marker ends it. */
internal fun animeSkipIntervals(timestamps: List<AnimeSkipTimestamp>): List<SkipInterval> {
    val sorted = timestamps.filter { it.at.isFinite() && it.at >= 0.0 }.sortedBy { it.at }
    return sorted.mapIndexedNotNull { index, timestamp ->
        val end = sorted.getOrNull(index + 1)?.at ?: return@mapIndexedNotNull null
        val type = when (timestamp.type.name.lowercase()) {
            "intro", "new intro" -> "op"
            "credits" -> "ed"
            "recap" -> "recap"
            else -> return@mapIndexedNotNull null
        }
        SkipInterval(timestamp.at, end, type, "animeskip").takeIf { it.hasUsableBounds() }
    }
}
