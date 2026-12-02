package com.nuvio.app.features.player.skip

import com.nuvio.app.features.anime.AnimeMalEpisodeLookup
import com.nuvio.app.features.anime.resolveAnimeMalEpisodeLookup
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.absoluteEpisodeNumber

/**
 * AnimeSkip can return episode numbers from multiple seasons for one show ID. Prefer the
 * requested season when available; when season metadata is missing, accept only an
 * unambiguous episode number instead of silently selecting the first season's segment.
 */
internal fun selectAnimeSkipEpisode(
    episodes: List<AnimeSkipEpisode>,
    episode: Int,
    season: Int?,
): AnimeSkipEpisode? {
    if (episode <= 0) return null
    val numberedMatches = episodes.filter { it.number?.toIntOrNull() == episode }
    if (numberedMatches.isEmpty()) return null

    if (season != null) {
        val seasonMatches = numberedMatches.filter { animeSkipSeasonNumber(it.season) == season }
        when (seasonMatches.size) {
            1 -> return seasonMatches.single()
            else -> if (seasonMatches.isNotEmpty()) return null
        }

        // A lone explicitly seasonal S1E1 record is not evidence for S4E1. Only
        // fall back when the upstream record omits the season coordinate entirely.
        return numberedMatches
            .filter { it.season.isNullOrBlank() }
            .singleOrNull()
    }

    return numberedMatches.singleOrNull()
}

/**
 * AnimeSkip season labels may add a descriptor after the numeric season (for example,
 * "4 Directors Cut"). Only consume a leading integer followed by whitespace/end so
 * fractional labels such as "4.5" cannot accidentally match season 4.
 */
private fun animeSkipSeasonNumber(value: String?): Int? {
    val label = value?.trim().orEmpty()
    val match = Regex("^(?:S)?0*([1-9][0-9]*)(?:\\s+.*)?$", RegexOption.IGNORE_CASE)
        .matchEntire(label) ?: return null
    return match.groupValues[1].toIntOrNull()
}

/**
 * Stable Compose key and MAL lookup input for the selected episode. Metadata can arrive
 * after playback starts, so keep the exact per-episode MAL ID and verified absolute number
 * in the key; a series-level MAL ID alone cannot distinguish that enrichment.
 */
internal data class AnimeEpisodeMappingKey(
    val seriesMalId: Int?,
    val episodeMalId: Int?,
    val absoluteEpisodeNumber: Int?,
    val entryEpisodeNumber: Int? = null,
) {
    fun resolve(season: Int?, episode: Int?): AnimeMalEpisodeLookup? = resolveAnimeMalEpisodeLookup(
        malId = seriesMalId,
        episodeMalId = episodeMalId,
        season = season,
        episode = episode,
        absoluteEpisode = absoluteEpisodeNumber,
        entryEpisode = entryEpisodeNumber,
    )
}

internal fun animeEpisodeMappingKey(
    meta: MetaDetails?,
    season: Int?,
    episode: Int?,
): AnimeEpisodeMappingKey {
    val episodeMeta = meta?.videos?.firstOrNull { it.season == season && it.episode == episode }
    return AnimeEpisodeMappingKey(
        seriesMalId = meta?.malId,
        episodeMalId = episodeMeta?.animeMalId,
        entryEpisodeNumber = episodeMeta?.animeEntryEpisode,
        absoluteEpisodeNumber = episodeMeta?.absoluteEpisodeNumber?.takeIf { it > 0 }
            ?: meta?.absoluteEpisodeNumber(season, episode),
    )
}

internal fun malSkipCacheKey(malId: String, episode: Int, imdbId: String?, imdbSeason: Int?, imdbEpisode: Int?): String =
    "mal:$malId:$episode:${imdbId ?: "?"}:${imdbSeason ?: "?"}:${imdbEpisode ?: "?"}"

internal fun kitsuSkipCacheKey(kitsuId: String, episode: Int, imdbId: String?, imdbSeason: Int?, imdbEpisode: Int?): String =
    "kitsu:$kitsuId:$episode:${imdbId ?: "?"}:${imdbSeason ?: "?"}:${imdbEpisode ?: "?"}"
