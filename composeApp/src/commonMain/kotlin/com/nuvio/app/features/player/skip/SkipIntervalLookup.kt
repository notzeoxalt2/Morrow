package com.nuvio.app.features.player.skip

internal sealed interface SkipIntervalLookup {
    data class Imdb(val imdbId: String, val season: Int, val episode: Int) : SkipIntervalLookup
    data class Mal(val malId: String, val episode: Int) : SkipIntervalLookup
    data class Kitsu(val kitsuId: String, val episode: Int) : SkipIntervalLookup
    data class AniList(val anilistId: String, val episode: Int) : SkipIntervalLookup
}

/** Never guess an entry-relative episode for a later TV season. */
internal fun resolveSimklAnimeEpisode(
    mapping: List<SimklIdResolver.EpisodeMapping>,
    season: Int,
    episode: Int,
): Int? {
    if (season <= 0 || episode <= 0) return null
    val matches = mapping.filter { it.tvdbSeason == season && it.tvdbEpisode == episode }
        .map { it.animeEpisode }.filter { it > 0 }.distinct()
    return when {
        matches.size == 1 -> matches.single()
        matches.size > 1 -> null
        season == 1 -> episode
        else -> null
    }
}

internal fun resolveSkipIntervalLookup(
    videoId: String?,
    season: Int?,
    episode: Int?,
    mappedMalId: Int? = null,
    mappedMalEpisode: Int? = null,
    absoluteEpisode: Int? = null,
    fallbackImdbId: String? = null,
): SkipIntervalLookup? {
    val normalizedId = videoId?.trim().orEmpty()
    val parts = normalizedId.split(':')
    fun fallbackImdb(): SkipIntervalLookup.Imdb? {
        val id = fallbackImdbId?.trim()?.takeIf { it.matches(Regex("tt\\d+", RegexOption.IGNORE_CASE)) } ?: return null
        val selectedSeason = season?.takeIf { it > 0 } ?: return null
        val selectedEpisode = episode?.takeIf { it > 0 } ?: return null
        return SkipIntervalLookup.Imdb(id, selectedSeason, selectedEpisode)
    }

    return when {
        // A verified episode-specific MAL coordinate can query AniSkip directly.
        // The IMDb ID is still passed separately to IntroDB by the caller.
        mappedMalId != null && mappedMalId > 0 && mappedMalEpisode != null && mappedMalEpisode > 0 ->
            SkipIntervalLookup.Mal(malId = mappedMalId.toString(), episode = mappedMalEpisode)

        normalizedId.startsWith("mal:", ignoreCase = true) -> {
            val embeddedMalId = parts.getOrNull(1)?.takeIf(String::isNotBlank) ?: return null
            val embeddedEpisode = parts.takeIf { it.size >= 3 }?.lastOrNull()?.toIntOrNull()
            val resolvedEpisode = mappedMalEpisode
                ?: absoluteEpisode
                ?: episode?.takeIf { season == null || season <= 1 }
                ?: embeddedEpisode?.takeIf { season == null || season <= 1 }
                ?: return fallbackImdb()
            SkipIntervalLookup.Mal(malId = mappedMalId?.toString() ?: embeddedMalId, episode = resolvedEpisode)
        }

        normalizedId.startsWith("kitsu:", ignoreCase = true) -> {
            val kitsuId = parts.getOrNull(1)?.takeIf(String::isNotBlank) ?: return null
            // A Kitsu ID may describe a whole run or a separate season. Without
            // a verified entry-specific coordinate, a season-local number alone
            // can select another episode's timestamps.
            if (season != null && season > 1) return fallbackImdb()
            val embeddedEpisode = parts.takeIf { it.size >= 3 }?.lastOrNull()?.toIntOrNull()
            val resolvedEpisode = episode ?: embeddedEpisode ?: return null
            SkipIntervalLookup.Kitsu(kitsuId = kitsuId, episode = resolvedEpisode)
        }

        normalizedId.startsWith("anilist:", ignoreCase = true) -> {
            val anilistId = parts.getOrNull(1)?.takeIf(String::isNotBlank) ?: return null
            val embeddedEpisode = parts.takeIf { it.size >= 3 }?.lastOrNull()?.toIntOrNull()
            val resolvedEpisode = mappedMalEpisode
                ?: episode
                ?: absoluteEpisode
                ?: embeddedEpisode
                ?: return fallbackImdb()
            SkipIntervalLookup.AniList(anilistId = anilistId, episode = resolvedEpisode)
        }

        parts.firstOrNull()?.startsWith("tt", ignoreCase = true) == true -> {
            val resolvedSeason = season ?: parts.getOrNull(1)?.toIntOrNull() ?: return null
            val resolvedEpisode = episode ?: parts.getOrNull(2)?.toIntOrNull() ?: return null
            SkipIntervalLookup.Imdb(
                imdbId = parts.first(),
                season = resolvedSeason,
                episode = resolvedEpisode,
            )
        }

        mappedMalId != null && mappedMalId > 0 -> {
            val resolvedEpisode = mappedMalEpisode
                ?: absoluteEpisode
                ?: episode?.takeIf { season == null || season <= 1 }
                ?: return fallbackImdb()
            SkipIntervalLookup.Mal(malId = mappedMalId.toString(), episode = resolvedEpisode)
        }

        else -> fallbackImdb()
    }
}
