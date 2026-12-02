package com.nuvio.app.features.plugins

import com.nuvio.app.features.details.MetaDetails

internal data class AnimeEntryCoordinate(val id: Int, val episode: Int, val title: String?)

internal fun MetaDetails?.animeEntryCoordinate(season: Int?, episode: Int?): AnimeEntryCoordinate? {
    if (season == null || episode == null) return null
    val candidates = this?.videos.orEmpty()
        .asSequence()
        .filter { it.season == season && it.episode == episode }
        .mapNotNull { video ->
            val id = video.animeEntryId?.takeIf { it > 0 } ?: return@mapNotNull null
            val number = video.animeEntryEpisode?.takeIf { it > 0 } ?: return@mapNotNull null
            AnimeEntryCoordinate(id, number, video.animeEntryTitle)
        }
        // Multiple metadata rows can describe the same episode. Identical
        // crosswalks are harmless; conflicting AniList coordinates are not.
        .distinctBy { it.id to it.episode }
        .toList()
    return candidates.singleOrNull()
}

/** Preserve ID namespaces when removing playback episode suffixes. */
internal fun contentParentId(videoId: String): String {
    val raw = videoId.trim()
    val slashNamespace = raw.substringBefore('/', missingDelimiterValue = "").lowercase()
    val value = if (slashNamespace in setOf("anilist", "mal", "kitsu", "tmdb", "imdb", "movie", "series")) {
        raw.replaceFirst('/', ':')
    } else {
        raw
    }
    val parts = value.split(':')
    return if (parts.size >= 2 && parts[0].lowercase() in setOf("anilist", "mal", "kitsu", "tmdb", "imdb", "movie", "series")) {
        parts.take(2).joinToString(":").substringBefore('/')
    } else value.substringBefore(':').substringBefore('/')
}

internal fun pluginContentId(
    videoId: String,
    season: Int?,
    episode: Int?,
    preferredLookupId: String? = null,
): String {
    val lookupId = preferredLookupId?.trim()?.takeIf(String::isNotBlank) ?: videoId
    if (lookupId.isBlank()) return lookupId
    return contentParentId(lookupId).removePrefix("tmdb:")
}

/** Prefer the canonical AniList/MAL identity so anime plugins don't receive only a TMDB/IMDb ID. */
internal fun animeProviderLookupId(meta: MetaDetails?, fallbackLookupId: String?): String? {
    val directAnimeId = meta?.id?.takeIf {
        it.substringBefore(':').lowercase() in setOf("anilist", "mal", "kitsu")
    }?.let(::contentParentId)
    if (directAnimeId?.startsWith("anilist:", ignoreCase = true) == true) return directAnimeId

    meta?.anilistId?.takeIf { it > 0 }?.let { return "anilist:$it" }
    directAnimeId?.let { return it }
    meta?.malId?.takeIf { it > 0 }?.let { return "mal:$it" }
    return fallbackLookupId?.trim()?.takeIf(String::isNotBlank)
}

/** Keep anime-native providers on anime IDs while crossover catalogs retain IMDb/TMDB lookup. */
internal fun pluginLookupIdForScraper(
    meta: MetaDetails?,
    fallbackLookupId: String?,
    isAnime: Boolean,
    isAnimeProvider: Boolean,
    resolvedAniListId: Int? = null,
): String? = when {
    // A selected episode can have an addon-specific video ID. Prefer the
    // title's canonical movie/TV ID when one is available so a provider is
    // queried for the intended title rather than that opaque episode ID.
    !isAnime -> fallbackLookupId?.trim()?.takeIf(::isCanonicalMediaLookupId)
    isAnimeProvider -> resolvedAniListId?.takeIf { it > 0 }?.let { "anilist:$it" }
        ?: animeProviderLookupId(meta, fallbackLookupId)
    else -> fallbackLookupId?.trim()?.takeIf(String::isNotBlank)
}

/** Do not replace an episode's usable ID with an opaque addon-specific parent. */
private val canonicalMediaLookupId = Regex(
    "^(?:(?:tmdb|movie|series):)?\\d+$|^(?:imdb:)?tt\\d+$",
    RegexOption.IGNORE_CASE,
)

private fun isCanonicalMediaLookupId(value: String): Boolean =
    canonicalMediaLookupId.matches(contentParentId(value))

/**
 * TMDB season/episode counted straight through (season 0 excluded):
 * Naruto S3E18 = 52 + 52 + 18 = 122.
 */
internal fun MetaDetails?.tmdbSequentialEpisode(season: Int?, episode: Int?): Int? {
    if (this == null || season == null || episode == null || season < 1 || episode < 1) return null
    val regular = videos.asSequence()
        .filter { (it.season ?: 0) > 0 && (it.episode ?: 0) > 0 }
        .map { it.season!! to it.episode!! }
        .distinct()
        .toList()
    if (regular.none { it.first == season && it.second == episode }) return null
    return regular.count { it.first < season } + episode
}

/**
 * When a TMDB show is one long AniList entry, map S/E to that entry's episode number.
 * Only used when the entry is long enough to hold the whole run (or is an ongoing long-runner),
 * so shows with one AniList entry per season are not mis-mapped.
 */
internal suspend fun singleEntryAnimeCoordinate(
    meta: MetaDetails?,
    season: Int?,
    episode: Int?,
    aniListId: Int?,
    title: String?,
): AnimeEntryCoordinate? {
    val id = aniListId?.takeIf { it > 0 } ?: return null
    val absolute = meta.tmdbSequentialEpisode(season, episode) ?: return null
    val entry = com.nuvio.app.features.anime.AnimeMetadataService.getAniListById(id) ?: return null
    val totalTmdbEpisodes = meta?.videos.orEmpty()
        .filter { (it.season ?: 0) > 0 && (it.episode ?: 0) > 0 }
        .distinctBy { it.season to it.episode }
        .size
    val entryEpisodes = entry.episodes
    val fits = when {
        entryEpisodes != null -> absolute <= entryEpisodes && entryEpisodes >= totalTmdbEpisodes * 9 / 10
        // Ongoing long-runners (One Piece, Conan) have no final count on AniList.
        else -> entry.status.equals("RELEASING", ignoreCase = true) && totalTmdbEpisodes >= 100
    }
    if (!fits) return null
    return AnimeEntryCoordinate(id = id, episode = absolute, title = title)
}
