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
