package com.nuvio.app.features.anime

import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.player.skip.animeEpisodeMappingKey

/** Key used by episode grids to mark filler: "season:episode" (season 0 when absent). */
internal fun animeEpisodeGridKey(season: Int?, episode: Int?): String = "${season ?: 0}:${episode ?: 0}"

/**
 * Returns grid keys ("season:episode") of the episodes that are filler, mapping each
 * season/episode to its MAL entry + episode first (handles TMDB seasons vs absolute
 * numbering). Empty for non-anime or when the filler list is unavailable.
 */
internal suspend fun animeFillerEpisodeKeys(meta: MetaDetails?): Set<String> {
    if (meta == null) return emptySet()
    val lookups = meta.videos.mapNotNull { video ->
        val episode = video.episode ?: return@mapNotNull null
        val lookup = animeEpisodeMappingKey(meta, video.season, episode).resolve(video.season, episode)
            ?: return@mapNotNull null
        animeEpisodeGridKey(video.season, episode) to lookup
    }
    if (lookups.isEmpty()) return emptySet()
    val fillerByMal = lookups.map { it.second.malId }.distinct()
        .associateWith { malId -> AnimeMetadataService.getFillerEpisodes(malId) }
    return lookups
        .filter { (_, lookup) -> lookup.episode in fillerByMal[lookup.malId].orEmpty() }
        .mapTo(mutableSetOf()) { it.first }
}
