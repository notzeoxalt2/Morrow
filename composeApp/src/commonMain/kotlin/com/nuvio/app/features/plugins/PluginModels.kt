package com.nuvio.app.features.plugins

import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Providers change often; check GitHub for newer versions at least every hour.
internal const val PLUGIN_REPOSITORY_REFRESH_INTERVAL_MS = 60 * 60 * 1_000L
// 60 s: a working provider is never cut off just for being slow; its streams still show the
// moment it answers, so nothing else waits on it.
internal const val PLUGIN_DEFAULT_EXECUTION_TIMEOUT_MS = 60_000L
internal const val PLUGIN_EXTENDED_EXECUTION_TIMEOUT_MS = 75_000L
/** JustAnime has a slow server index; MeguAnimes performs a wider server fan-out. */
internal const val PLUGIN_SLOW_CATALOG_EXECUTION_TIMEOUT_MS = 60_000L
/**
 * Bound simultaneous JS runtimes and provider requests to avoid UI and network overload.
 * Phones and TVs keep 12; desktop raises it at startup (see desktop `Main.kt`) because
 * provider lookups are almost entirely network waits, and with ~45 providers a cap of 12
 * made the stream list arrive in four or five slow waves.
 */
internal object PluginConcurrency {
    @kotlin.concurrent.Volatile
    var limit: Int = 12
}
internal val MAX_CONCURRENT_PLUGIN_STREAM_LOOKUPS: Int get() = PluginConcurrency.limit

/**
 * Marks provider lookups nobody is looking at yet (next-episode preload, Continue Watching and
 * details-page warm-ups). They run in a small pool of their own, so they can never hold the slots
 * of the source list the user just opened (that made AnimeSalt sit on "Fetching…" for ~50 s
 * while the preload of the same episode held every slot).
 */
internal object BackgroundPluginLookup : AbstractCoroutineContextElement(BackgroundPluginLookupKey)
internal object BackgroundPluginLookupKey : CoroutineContext.Key<BackgroundPluginLookup>
internal const val MAX_BACKGROUND_PLUGIN_LOOKUPS = 4
internal const val PLUGIN_VERIFIED_ANIME_MAPPING_REQUIRED =
    "Skipped to avoid the wrong episode: this provider needs a verified absolute episode mapping."
internal const val PLUGIN_ANIME_EPISODE_FORMAT_UNVERIFIED =
    "Skipped to avoid the wrong episode: this provider's numbering has not been verified for later seasons."

/** Keep the caller's timeout aligned with the runtime for providers that enumerate multiple servers. */
internal fun pluginExecutionTimeoutMs(scraperId: String): Long {
    val providerId = scraperId.substringAfterLast(':').lowercase()
    // 4KHDHub/HDHub4u validate every link before returning; with dozens of providers
    // sharing the network that can pass 15 s, so they got cut off and never showed up.
    val extendedLookupProviders = listOf(
        "aniflix", "anikage", "animesalt", "saltanime", "animegg",
        "4khdhub", "hdhub4u",
    )
    return when {
        providerId == "justanime" || providerId.startsWith("justanime-") ||
            providerId == "meguanimes" || providerId.startsWith("meguanimes-") -> PLUGIN_SLOW_CATALOG_EXECUTION_TIMEOUT_MS
        extendedLookupProviders.any { providerId == it || providerId.startsWith("$it-") } -> PLUGIN_EXTENDED_EXECUTION_TIMEOUT_MS
        else -> PLUGIN_DEFAULT_EXECUTION_TIMEOUT_MS
    }
}

internal fun isPluginRepositoryRefreshDue(
    lastUpdatedEpochMs: Long,
    nowEpochMs: Long,
): Boolean = lastUpdatedEpochMs <= 0L ||
    nowEpochMs - lastUpdatedEpochMs >= PLUGIN_REPOSITORY_REFRESH_INTERVAL_MS

internal fun isBundledPluginRepositoryRefreshDue(
    installedVersion: String?,
    bundledVersion: String?,
): Boolean = bundledVersion.isNullOrBlank() || installedVersion != bundledVersion

@Serializable
data class PluginManifest(
    val name: String,
    val version: String,
    val description: String? = null,
    val author: String? = null,
    val scrapers: List<PluginManifestScraper> = emptyList(),
)

@Serializable
data class PluginManifestScraper(
    val id: String,
    val name: String,
    val description: String? = null,
    val version: String,
    val filename: String,
    @SerialName("supportedTypes") val supportedTypes: List<String> = listOf("movie", "tv"),
    val enabled: Boolean = true,
    val hasSettings: Boolean = false,
    val logo: String? = null,
    @SerialName("contentLanguage") val contentLanguage: List<String>? = null,
    @SerialName("supportedPlatforms") val supportedPlatforms: List<String>? = null,
    @SerialName("disabledPlatforms") val disabledPlatforms: List<String>? = null,
    val formats: List<String>? = null,
    @SerialName("supportedFormats") val supportedFormats: List<String>? = null,
    @SerialName("supportsExternalPlayer") val supportsExternalPlayer: Boolean? = null,
    val limited: Boolean? = null,
    /** "season-local", "absolute", or "anilist-entry" for anime episode coordinates. */
    val animeEpisodeNumbering: String? = null,
    /** Display tags from the manifest, e.g. "cartoon". */
    val tags: List<String>? = null,
)

data class PluginRepositoryItem(
    val manifestUrl: String,
    val name: String,
    val description: String? = null,
    val version: String? = null,
    val scraperCount: Int = 0,
    val lastUpdated: Long = 0L,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
)

data class PluginScraper(
    val id: String,
    val repositoryUrl: String,
    val name: String,
    val description: String,
    val version: String,
    val filename: String,
    val supportedTypes: List<String>,
    val enabled: Boolean,
    val manifestEnabled: Boolean,
    val hasSettings: Boolean = false,
    val logo: String? = null,
    val contentLanguage: List<String> = emptyList(),
    val formats: List<String>? = null,
    val animeEpisodeNumbering: String? = null,
    val tags: List<String> = emptyList(),
    val code: String,
) {
    fun supportsType(type: String): Boolean {
        val normalizedType = normalizePluginType(type)
        if (normalizedType == "anime") {
            // Movie/TV adapters are not Anime adapters merely because Anime is
            // transported through a TV or movie route. Anime crossover sources
            // must declare anime support, or be a known Anime-specific adapter.
            return supportedTypes.any { normalizePluginType(it) == "anime" } || isAnimeProvider()
        }
        return supportedTypes.map { normalizePluginType(it) }.contains(normalizedType)
    }
}

/** Keep a previously downloaded adapter visible if its manifest still lists it but the update is unreachable. */
internal fun PluginScraper.retainCachedCodeAfterLoadFailure(
    scraperId: String,
    repositoryUrl: String,
    manifestScraper: PluginManifestScraper,
): PluginScraper = copy(
    id = scraperId,
    repositoryUrl = repositoryUrl,
    name = cleanProviderDisplayName(manifestScraper.name),
    description = listOfNotNull(
        manifestScraper.description?.takeIf(String::isNotBlank),
        "Using cached provider code v$version because the latest script could not be downloaded.",
    ).joinToString(" "),
    // Keep the version of the code that is actually running instead of claiming the failed update was installed.
    version = version,
    filename = manifestScraper.filename,
    supportedTypes = manifestScraper.supportedTypes,
    enabled = when {
        !manifestScraper.enabled -> false
        manifestEnabled -> enabled
        else -> true
    },
    manifestEnabled = manifestScraper.enabled,
    hasSettings = manifestScraper.hasSettings,
    logo = manifestScraper.logo,
    contentLanguage = manifestScraper.contentLanguage ?: emptyList(),
    formats = manifestScraper.formats ?: manifestScraper.supportedFormats,
    animeEpisodeNumbering = manifestScraper.animeEpisodeNumbering,
    tags = manifestScraper.tags.orEmpty(),
)

/** True when this scraper declares Anime support or has a recognizable Anime adapter identity. */
internal fun PluginScraper.isAnimeProvider(): Boolean {
    if (supportedTypes.any { normalizePluginType(it) == "anime" }) return true

    // Older Anime repos sometimes advertised their adapters as TV-only. Keep
    // those known identities working without classifying any title/name that
    // merely happens to contain the word "anime" as an Anime source.
    val scraperId = id.substringAfterLast(':').providerIdentityKey()
    val scraperName = name.providerIdentityKey()
    return scraperId in knownAnimeProviderIdentities || scraperName in knownAnimeProviderIdentities
}

private val knownAnimeProviderIdentities = setOf(
    "anidap", "anikage", "animesalt", "hianime", "hianimesite", "hianimes", "zoro",
    "animepahe", "anidb", "anikoto", "anikototv", "aniwaves", "anitaku", "anistream", "miruro",
    "reanime", "animeheaven", "kurage", "animedekho", "animenexus", "animex", "justanime",
    "just4anime", "lunar", "lunarx", "saltanime", "marin", "yugen", "kickassanime", "kaa",
    "allanime", "otaku", "otakustreamers", "otakutsu", "animegg", "animeworld", "watchanimeworld",
    "meguanimes", "aniflix", "anichan", "aniclipse", "aniclover", "anify", "anihq", "anikura",
    "anikuro", "anilast", "anilight", "animeloads", "animesilo", "animedunya", "animedex",
    "animegers", "animekizz", "animelok", "animenosub", "animeonsen", "animeparadise", "animestream",
    "animeya", "animeyubi", "animo", "animotvslash", "anipm", "anisnatch", "aniworld", "anixo",
    "anizone", "av1encodes", "bettermelon", "enma", "fireanime", "gotaku", "itachi", "kaizokuanime",
    "kaori", "kawaiianime", "kayoanimetv", "kazora", "kimoi", "kisskh", "kyren", "luffytv",
    "megaplay", "mkissa", "nekowatch", "onianime", "pimpanime", "ramenflix", "sankanime", "senshi",
    "shiro", "streamx", "watchanimex", "wco", "xanime", "yomi", "yumezone", "zenkai", "jjba",
    "animejoker", "blakiteanime", "anime4u", "animedrive", "toonworld4all", "desidubanime",
    "raretoonsindia", "animesogo", "kartoons", "kartoonsme", "ag48anime",
)

private fun String.providerIdentityKey(): String =
    lowercase().filter(Char::isLetterOrDigit)

/** Keep generic movie/TV providers out of Anime; anime crossover adapters must declare or identify Anime support. */
/** Anime adapters always run; movie/TV providers also run for anime (they often have 4K). */
internal fun PluginScraper.supportsAnimeRoute(isSeries: Boolean): Boolean =
    isAnimeProvider() || animeRequestType(isSeries) != null

/**
 * Merge Anime-native adapters with movie/TV providers that support the same
 * route. Anime adapters keep display priority.
 */
internal fun mergeAnimeRouteScrapers(
    animeScrapers: List<PluginScraper>,
    conventionalScrapers: List<PluginScraper>,
    isSeries: Boolean,
): List<PluginScraper> = (animeScrapers + conventionalScrapers)
    .filter { it.supportsAnimeRoute(isSeries) }
    .distinctBy { "${it.repositoryUrl.trimEnd('/').lowercase()}|${it.id.lowercase()}" }
    .prioritizeAnimeProviderDisplayOrder()

/** Give the two user-pinned anime sources stable placement and preserve all other manifest order. */
internal fun List<PluginScraper>.prioritizeAnimeProviderDisplayOrder(): List<PluginScraper> =
    withIndex()
        .sortedWith(compareBy<IndexedValue<PluginScraper>> { it.value.animeProviderDisplayPriority() }.thenBy { it.index })
        .map { it.value }

private fun PluginScraper.animeProviderDisplayPriority(): Int = when (
    id.substringAfterLast(':').lowercase().filter(Char::isLetterOrDigit)
) {
    "animesalt" -> 0
    "hianime", "hianimesite" -> 1
    else -> 2
}

/** Choose the provider's declared route for anime crossovers instead of forcing every scraper to `anime`. */
internal fun PluginScraper.animeRequestType(isSeries: Boolean): String? = when {
    // Anime adapters often keep a legacy TV/movie declaration for catalog
    // compatibility. Preserve anime context so their code receives anime IDs,
    // title aliases, and episode coordinates.
    isAnimeProvider() -> "anime"
    isSeries && supportedTypes.any { normalizePluginType(it) == "tv" } -> "tv"
    !isSeries && supportedTypes.any { normalizePluginType(it) == "movie" } -> "movie"
    else -> null
}

private val absoluteEpisodeAnimeProviderIds = setOf(
    // These catalogs expose the title as one flat episode list. Providers that
    // address a specific AniList installment are listed separately below.
    "animeheaven", "anikoto-site", "anikototv",
)

// Remote manifests may predate the numbering field. These native catalogs
// expose separate season pages, so keep their older cached copies season-local.
private val seasonLocalAnimeProviderIds = setOf(
    "animesalt", "saltanime", "animeworld", "watchanimeworld",
)

// These site catalogs label requests season-locally, but some seasons encode
// the episode path using a franchise-wide suffix (for example, Naruto S5E41
// is listed by its site as 5x220). The absolute crosswalk is an optional hint:
// the adapters can still use catalogs whose season episodes start at 1.
private val seasonLocalAnimeProvidersWithFranchiseOffsets = setOf("animesalt", "saltanime")

// Old bundles with these IDs are wrappers around Anidap's shared resolver,
// not verified adapters for the sites named by their labels. Keep the guard
// effective for already-cached manifests that do not yet declare a mode.
private val unverifiedAnimeEpisodeProviderIds = setOf(
    "animepahe", "anidb", "aniwaves", "anitaku", "kurage", "anime-nexus", "lunarx",
)

private val aniListEntryEpisodeProviderIds = setOf(
    "anikage", "anidap", "anistream", "animex", "justanime", "miruro",
    "reanime", "meguanimes", "aniflix", "kickassanime", "animegg", "hianime-site",
)

/** These adapters look up an AniList installment and number episodes inside that entry. */
internal fun PluginScraper.usesAniListEntryEpisodeNumbering(): Boolean = when (animeEpisodeNumbering?.trim()?.lowercase()) {
    "anilist-entry" -> true
    "absolute", "season-local" -> false
    else -> id.substringAfterLast(':').trim().lowercase() in aniListEntryEpisodeProviderIds
}

/** Whether this provider expects flat, absolute numbering for Anime episodes. */
internal fun PluginScraper.usesAbsoluteAnimeEpisodeNumbering(): Boolean = when (animeEpisodeNumbering?.trim()?.lowercase()) {
    "absolute" -> true
    "season-local", "anilist-entry" -> false
    else -> id.substringAfterLast(':').trim().lowercase() in absoluteEpisodeAnimeProviderIds
}

private fun PluginScraper.usesSeasonLocalAnimeEpisodeNumbering(): Boolean = when (animeEpisodeNumbering?.trim()?.lowercase()) {
    "season-local" -> true
    "absolute", "anilist-entry", "unverified" -> false
    else -> id.substringAfterLast(':').trim().lowercase() in seasonLocalAnimeProviderIds
}

internal fun PluginScraper.animeEpisodeNumberingMode(): String {
    val declared = animeEpisodeNumbering?.trim()?.lowercase()
    return when (declared) {
        "absolute" -> "absolute"
        "season-local" -> "season-local"
        "anilist-entry" -> "anilist-entry"
        "unverified" -> "unverified"
        else -> when {
            usesAniListEntryEpisodeNumbering() -> "anilist-entry"
            usesAbsoluteAnimeEpisodeNumbering() -> "absolute"
            usesSeasonLocalAnimeEpisodeNumbering() -> "season-local"
            id.substringAfterLast(':').trim().lowercase() in unverifiedAnimeEpisodeProviderIds -> "unverified"
            // An undeclared contract is not evidence of season-local numbering.
            // The repositories will skip later-season requests until the adapter
            // or manifest provides a verified mapping.
            else -> "unverified"
        }
    }
}

/** Avoid asking an adapter with no established numbering contract for later-season episodes. */
internal fun PluginScraper.requiresVerifiedAnimeEpisodeNumbering(
    season: Int?,
    isAnime: Boolean,
): Boolean = isAnime &&
    isAnimeProvider() &&
    animeEpisodeNumberingMode() == "unverified" &&
    season != null && season > 1

/** Avoid querying a flat catalog with a season-local number when the mapping is unknown. */
internal fun PluginScraper.requiresVerifiedAbsoluteAnimeEpisode(
    season: Int?,
    absoluteAnimeEpisode: Int?,
    isAnime: Boolean,
): Boolean = isAnime &&
    isAnimeProvider() &&
    usesAbsoluteAnimeEpisodeNumbering() &&
    season != null && season > 1 &&
    absoluteAnimeEpisode?.let { it > 0 } != true

/** Whether a season-local adapter can use the whole-series number to resolve an offset site URL. */
internal fun PluginScraper.needsAbsoluteAnimeEpisodeHint(
    season: Int?,
    isAnime: Boolean,
): Boolean = isAnime &&
    isAnimeProvider() &&
    animeEpisodeNumberingMode() == "season-local" &&
    (season ?: 0) > 1 &&
    id.substringAfterLast(':').trim().lowercase() in seasonLocalAnimeProvidersWithFranchiseOffsets

/** Explicit manifest metadata wins; known flat-catalog adapters also survive stale manifests. */
internal fun PluginScraper.episodeArgument(
    episode: Int?,
    absoluteAnimeEpisode: Int?,
    isAnime: Boolean,
    season: Int? = null,
): Int? {
    if (!isAnime || !isAnimeProvider()) return episode
    val usesAbsoluteNumbering = animeEpisodeNumberingMode() == "absolute"
    if (!usesAbsoluteNumbering) return episode
    return absoluteAnimeEpisode?.takeIf { it > 0 }
        ?: episode?.takeIf { season == null || season <= 1 }
}

data class PluginRuntimeResult(
    val title: String,
    val name: String? = null,
    val url: String,
    val quality: String? = null,
    val size: String? = null,
    val language: String? = null,
    val provider: String? = null,
    val type: String? = null,
    val seeders: Int? = null,
    val peers: Int? = null,
    val infoHash: String? = null,
    val headers: Map<String, String>? = null,
    val subtitles: List<PluginSubtitleResult>? = null,
    /** Provider's own link check: "ok" | "responds" | "unknown". */
    val morrowCheck: String? = null,
    /** false when the provider knows the link can't seek (no byte ranges). */
    val seekable: Boolean? = null,
    /** Provider measured the link as slow, and its speed in MB/s when known. */
    val morrowSlow: Boolean? = null,
    val morrowSpeedMBps: Double? = null,
    /** The same file on a host that can seek, for links that can't (Google 10Gbps). */
    val morrowSeekUrl: String? = null,
)

@Serializable
data class PluginSubtitleResult(
    val url: String,
    val language: String,
    val name: String? = null,
    val headers: Map<String, String>? = null
)

data class PluginsUiState(
    val pluginsEnabled: Boolean = true,
    val groupStreamsByRepository: Boolean = false,
    val repositories: List<PluginRepositoryItem> = emptyList(),
    val scrapers: List<PluginScraper> = emptyList(),
)

sealed interface AddPluginRepositoryResult {
    data class Success(val repository: PluginRepositoryItem) : AddPluginRepositoryResult
    data class Error(val message: String) : AddPluginRepositoryResult
}

@Serializable
internal data class StoredPluginsState(
    val pluginsEnabled: Boolean = true,
    val groupStreamsByRepository: Boolean = false,
    val repositories: List<StoredPluginRepository> = emptyList(),
    val scrapers: List<StoredPluginScraper> = emptyList(),
)

@Serializable
internal data class StoredPluginRepository(
    val manifestUrl: String,
    val name: String,
    val description: String? = null,
    val version: String? = null,
    val scraperCount: Int = 0,
    val lastUpdated: Long = 0L,
)

@Serializable
internal data class StoredPluginScraper(
    val id: String,
    val repositoryUrl: String,
    val name: String,
    val description: String,
    val version: String,
    val filename: String,
    val supportedTypes: List<String>,
    val enabled: Boolean,
    val manifestEnabled: Boolean,
    val hasSettings: Boolean = false,
    val logo: String? = null,
    val contentLanguage: List<String> = emptyList(),
    val formats: List<String>? = null,
    val animeEpisodeNumbering: String? = null,
    val tags: List<String> = emptyList(),
    val code: String? = null,
)

internal data class RestoredPluginScraper(
    val scraper: PluginScraper,
    val requiresMigration: Boolean,
)

internal fun PluginsUiState.toStoredPluginsState(): StoredPluginsState =
    StoredPluginsState(
        pluginsEnabled = pluginsEnabled,
        groupStreamsByRepository = groupStreamsByRepository,
        repositories = repositories.map { repository ->
            StoredPluginRepository(
                manifestUrl = repository.manifestUrl,
                name = repository.name,
                description = repository.description,
                version = repository.version,
                scraperCount = repository.scraperCount,
                lastUpdated = repository.lastUpdated,
            )
        },
        scrapers = scrapers.map(PluginScraper::toStoredPluginScraper),
    )

internal fun PluginScraper.toStoredPluginScraper(): StoredPluginScraper =
    StoredPluginScraper(
        id = id,
        repositoryUrl = repositoryUrl,
        name = name,
        description = description,
        version = version,
        filename = filename,
        supportedTypes = supportedTypes,
        enabled = enabled,
        manifestEnabled = manifestEnabled,
        hasSettings = hasSettings,
        logo = logo,
        contentLanguage = contentLanguage,
        formats = formats,
        animeEpisodeNumbering = animeEpisodeNumbering,
        tags = tags,
        code = null,
    )

internal fun StoredPluginScraper.restorePluginScraper(
    loadCachedCode: (String) -> String?,
): RestoredPluginScraper? {
    val cachedCode = loadCachedCode(id)
    val resolvedCode = cachedCode ?: code ?: return null
    return RestoredPluginScraper(
        scraper = PluginScraper(
            id = id,
            repositoryUrl = repositoryUrl,
            name = name,
            description = description,
            version = version,
            filename = filename,
            supportedTypes = supportedTypes,
            enabled = enabled,
            manifestEnabled = manifestEnabled,
            hasSettings = hasSettings,
            logo = logo,
            contentLanguage = contentLanguage,
            formats = formats,
            animeEpisodeNumbering = animeEpisodeNumbering,
            tags = tags,
            code = resolvedCode,
        ),
        requiresMigration = code != null,
    )
}

internal fun normalizePluginType(value: String): String =
    when (value.trim().lowercase().replace('_', ' ').replace('-', ' ').replace(Regex("\\s+"), " ")) {
        "series", "show", "shows", "tv show", "tv shows", "tv series", "other" -> "tv"
        "movies", "film", "films", "feature film", "feature films" -> "movie"
        else -> value.trim().lowercase()
    }

/**
 * Drop leading emoji / mis-encoded symbol words from a provider name
 * ("🎬 MoviesHunt", "≡ƒÄ¼ MoviesHunt" -> "MoviesHunt"). Words with any ASCII
 * letter or digit are kept, so real names are never changed.
 */
internal fun cleanProviderDisplayName(name: String): String {
    val words = name.trim().split(' ', '\t').filter { it.isNotEmpty() }
    val firstReal = words.indexOfFirst { word -> word.any { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' } }
    if (firstReal <= 0) return name.trim()
    return words.drop(firstReal).joinToString(" ")
}
