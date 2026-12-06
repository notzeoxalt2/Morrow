package com.nuvio.app.features.home

import com.nuvio.app.features.addons.ManagedAddon
import com.nuvio.app.features.catalog.CatalogTarget

data class MetaPreview(
    val id: String,
    val type: String,
    val name: String,
    val poster: String? = null,
    val banner: String? = null,
    val logo: String? = null,
    val posterShape: PosterShape = PosterShape.Poster,
    val description: String? = null,
    val releaseInfo: String? = null,
    val rawReleaseDate: String? = null,
    val popularity: Double? = null,
    val voteCount: Int? = null,
    val imdbRating: String? = null,
    val genres: List<String> = emptyList(),
)

fun MetaPreview.stableKey(): String = "$type:$id"

enum class PosterShape {
    Poster,
    Square,
    Landscape,
}

data class HomeCatalogSection(
    val key: String,
    val title: String,
    val subtitle: String,
    val addonName: String,
    val target: CatalogTarget,
    val items: List<MetaPreview>,
    val availableItemCount: Int = items.size,
    val hasMore: Boolean = false,
)

fun HomeCatalogSection.canOpenCatalog(previewLimit: Int): Boolean =
    availableItemCount > previewLimit || hasMore

data class HomeUiState(
    val isLoading: Boolean = false,
    val heroItems: List<MetaPreview> = emptyList(),
    val sections: List<HomeCatalogSection> = emptyList(),
    val errorMessage: String? = null,
)

enum class HomeMediaFilter {
    All,
    TvShows,
    Movies,
    Anime,
}

internal fun HomeMediaFilter.matchesContentType(type: String): Boolean = when (this) {
    HomeMediaFilter.All -> true
    HomeMediaFilter.TvShows -> type.isTvShowContentType()
    HomeMediaFilter.Movies -> type.isMovieContentType()
    HomeMediaFilter.Anime -> type.lowercase().trim() == "anime"
}

private val ANIME_ID_PREFIXES = listOf("kitsu:", "mal:", "anilist:", "anidb:", "myanimelist:")
private val ANIME_WORD = Regex("(?i)\\banime\\b")
private val ANIME_SOURCE_HINTS = listOf("kitsu", "anilist", "myanimelist", "anime")

internal fun isAnimeId(id: String?): Boolean {
    val value = id?.lowercase()?.trim().orEmpty()
    return ANIME_ID_PREFIXES.any { value.startsWith(it) }
}

/** Matches an item by type, and for the Anime tab also by anime-database ids. */
internal fun HomeMediaFilter.matchesItem(type: String, id: String?): Boolean =
    matchesContentType(type) || (this == HomeMediaFilter.Anime && isAnimeId(id))

internal fun HomeMediaFilter.matchesSection(section: HomeCatalogSection): Boolean {
    // Morrow's anime catalogue rows belong to the Anime tab only.
    if (section.key.startsWith(PersonalizedHomeRepository.ANIME_ROW_PREFIX)) return this == HomeMediaFilter.Anime
    if (this != HomeMediaFilter.Anime) return matchesContentType(section.target.contentType)
    if (matchesContentType(section.target.contentType)) return true
    if (ANIME_WORD.containsMatchIn(section.title) || ANIME_WORD.containsMatchIn(section.subtitle)) return true
    if (ANIME_WORD.containsMatchIn(section.addonName)) return true
    val manifest = (section.target as? CatalogTarget.Addon)?.manifestUrl?.lowercase().orEmpty()
    if (ANIME_SOURCE_HINTS.any { manifest.contains(it) }) return true
    val items = section.items
    return items.isNotEmpty() && items.count { isAnimeId(it.id) || it.type.equals("anime", true) } * 2 >= items.size
}

internal fun String.isTvShowContentType(): Boolean = lowercase().trim() in setOf(
    "series",
    "tv",
    "show",
    "shows",
    "tvshow",
    "tvshows",
    "anime",
    "cartoon",
    "cartoons",
    "cartoon-series",
)

internal fun String.isMovieContentType(): Boolean = lowercase().trim() in setOf(
    "movie",
    "movies",
    "film",
    "films",
    "cartoon-movie",
    "cartoon-movies",
)

internal fun shouldShowInitialHomeLoading(
    hasRenderableHomeRows: Boolean,
    addonManifestsLoading: Boolean,
    homeCatalogLoading: Boolean,
): Boolean = !hasRenderableHomeRows && (addonManifestsLoading || homeCatalogLoading)

internal fun shouldShowHomeHeroSlot(
    heroEnabled: Boolean,
    hasHeroItems: Boolean,
    isResolvingHeroSources: Boolean,
    hasRenderableHomeRows: Boolean,
): Boolean = heroEnabled && (hasHeroItems || isResolvingHeroSources || hasRenderableHomeRows)

internal data class CatalogRequest(
    val addon: ManagedAddon,
    val catalogId: String,
    val catalogName: String,
    val type: String,
    val supportsPagination: Boolean,
)
