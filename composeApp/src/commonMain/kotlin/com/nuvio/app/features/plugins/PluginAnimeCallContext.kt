package com.nuvio.app.features.plugins

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

private val pluginAnimeIdPattern = Regex("^(?:(?:tmdb|imdb|anilist|mal|kitsu):.+|tt\\d+(?::.+)?)$", RegexOption.IGNORE_CASE)

/** Pick a real title for title-search adapters; never send an ID as a search title. */
internal fun resolvePluginAnimeTitle(
    providerEntryTitle: String?,
    metadataTitle: String?,
    fallbackTitle: String?,
    videoId: String? = null,
): String? {
    val normalizedVideoId = videoId?.trim()?.takeIf(String::isNotBlank)
    return sequenceOf(providerEntryTitle, metadataTitle, fallbackTitle)
        .mapNotNull { it?.trim()?.takeIf(String::isNotBlank) }
        .firstOrNull { candidate ->
            candidate != normalizedVideoId && !pluginAnimeIdPattern.matches(candidate)
        }
}

/** Keep the preferred installment title first and expose canonical aliases as bounded fallbacks. */
internal fun resolvePluginAnimeTitleAliases(
    preferredTitle: String?,
    aliases: List<String>,
    fallbackTitle: String? = null,
): List<String> {
    val candidates = buildList {
        add(preferredTitle)
        addAll(aliases)
        add(fallbackTitle)
    }
    val seen = mutableSetOf<String>()
    return candidates.mapNotNull { raw ->
        val title = raw?.trim()?.takeIf(String::isNotBlank) ?: return@mapNotNull null
        if (pluginAnimeIdPattern.matches(title)) return@mapNotNull null
        val key = title.lowercase().filter(Char::isLetterOrDigit)
        if (key.isBlank() || !seen.add(key)) return@mapNotNull null
        title
    }.take(24)
}

internal fun isAnimePluginRequest(
    mediaType: String,
    animeEpisodeNumber: Int?,
    animeTitle: String?,
    animeSeasonEpisodeNumber: Int?,
    animeMalId: Int?,
    animeEpisodeMalId: Int?,
): Boolean = mediaType.equals("anime", ignoreCase = true) ||
    animeEpisodeNumber != null || animeTitle != null || animeSeasonEpisodeNumber != null ||
    animeMalId != null || animeEpisodeMalId != null

/**
 * Anime metadata passed to plugin adapters even when their manifest route is
 * declared as `tv` or `movie`. The regular route stays intact so legacy
 * providers keep their expected function signature.
 */
internal fun buildPluginAnimeCallContext(
    isAnimeRequest: Boolean,
    numbering: String,
    season: Int?,
    episode: Int?,
    absoluteEpisode: Int?,
    title: String?,
    seriesMalId: Int?,
    episodeMalId: Int?,
    mappedAniListId: Int?,
    mappedEnglishTitle: String?,
    entryEpisode: Int? = null,
    titleAliases: List<String> = emptyList(),
): Map<String, String> {
    if (!isAnimeRequest) return emptyMap()

    return buildMap {
        put("animeRequest", "true")
        put("animeEpisodeNumbering", numbering)
        (episode ?: 0).takeIf { it > 0 }?.let { put("animeSeasonEpisode", it.toString()) }
        season?.let { put("animeSeason", it.toString()) }
        absoluteEpisode?.takeIf { it > 0 }?.let { put("animeEpisodeAbsolute", it.toString()) }
        val providerEpisode = when (numbering) {
            // The primary AniList entry is the installment for season 1, so
            // its episode coordinate is the regular episode argument. Later
            // installments pass their verified crosswalk explicitly.
            "anilist-entry" -> entryEpisode ?: episode
            "absolute" -> absoluteEpisode
            else -> episode
        }
        providerEpisode?.takeIf { it > 0 }?.let { put("animeEpisode", it.toString()) }
        (title?.takeIf(String::isNotBlank) ?: mappedEnglishTitle?.takeIf(String::isNotBlank))
            ?.let { put("animeTitle", it) }
        val aliases = resolvePluginAnimeTitleAliases(
            preferredTitle = title ?: mappedEnglishTitle,
            aliases = titleAliases,
        )
        if (aliases.isNotEmpty()) {
            put("animeTitleAliases", JsonArray(aliases.map(::JsonPrimitive)).toString())
        }
        seriesMalId?.takeIf { it > 0 }?.let { put("animeMalId", it.toString()) }
        episodeMalId?.takeIf { it > 0 }?.let { put("animeEpisodeMalId", it.toString()) }
        mappedAniListId?.takeIf { it > 0 }?.let { put("anilistId", it.toString()) }
    }
}
