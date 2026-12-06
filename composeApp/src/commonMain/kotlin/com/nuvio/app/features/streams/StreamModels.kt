package com.nuvio.app.features.streams

import com.nuvio.app.core.build.AppFeaturePolicy
import kotlinx.serialization.Serializable

@Serializable
data class StreamSubtitle(
    val url: String,
    val language: String,
    val name: String? = null,
    val headers: Map<String, String>? = null
)

data class StreamItem(
    val name: String? = null,
    val title: String? = null,
    val description: String? = null,
    val url: String? = null,
    val infoHash: String? = null,
    val fileIdx: Int? = null,
    val externalUrl: String? = null,
    val sources: List<String> = emptyList(),
    val sourceName: String? = null,
    val addonName: String,
    val addonId: String,
    val addonLogo: String? = null,
    val streamType: String? = null,
    val behaviorHints: StreamBehaviorHints = StreamBehaviorHints(),
    val clientResolve: StreamClientResolve? = null,
    val debridCacheStatus: StreamDebridCacheStatus? = null,
    val externalSubtitles: List<StreamSubtitle> = emptyList(),
    val badges: List<StreamBadge> = emptyList(),
    /** Other sections with the same media path and non-auth query parameters. */
    val sameLinkAlsoOn: List<String> = emptyList(),
    /** Other sections offering the same torrent hash; selected file may differ. */
    val sameTorrentAlsoOn: List<String> = emptyList(),
    /** Language declared by the source provider; this is not proof of a decoded audio track. */
    val declaredAudioLanguage: String? = null,
) {
    val streamLabel: String
        get() = name?.takeIf { it.isNotBlank() } ?: "Stream"

    val streamSubtitle: String?
        get() = description

    /** Preserve a plugin's actual provider when its repository is displayed as one group. */
    val playbackProviderName: String
        get() = if (addonId.startsWith("plugin:") || addonId.startsWith("plugin-repo:")) {
            sourceName?.trim()?.takeIf { it.isNotEmpty() } ?: addonName
        } else {
            addonName
        }

    val directPlaybackUrl: String?
        get() = url?.trim()?.takeIf { it.isNotEmpty() }

    /**
     * First URL that can be handed directly to a player or HTTP consumer.
     * `magnet:` and `torrent://` URLs are filtered out. `externalUrl` is not
     * a media URL in the Stremio SDK contract and must be opened externally.
     */
    val playableDirectUrl: String?
        get() = directPlaybackUrl?.takeIf { !it.isMagnetLink() && !it.isTorrentSchemeUrl() }

    val externalOpenUrl: String?
        get() = externalUrl
            ?.trim()
            ?.takeIf { it.isNotEmpty() && !it.isMagnetLink() && !it.isTorrentSchemeUrl() }

    val shouldOpenExternally: Boolean
        get() = url.isNullOrBlank() &&
            infoHash.isNullOrBlank() &&
            clientResolve == null &&
            externalOpenUrl != null

    val torrentMagnetUri: String?
        get() = listOfNotNull(url, externalUrl)
            .firstOrNull { it.isMagnetLink() }

    val torrentSchemeUri: String?
        get() = listOfNotNull(url, externalUrl)
            .firstOrNull { it.isTorrentSchemeUrl() }

    val isDirectDebridStream: Boolean
        get() = clientResolve?.isDirectDebridCandidate == true

    val isInstalledAddonStream: Boolean
        get() = addonId.startsWith("addon:")

    val isTorrentStream: Boolean
        get() = !isDirectDebridStream && (
            !infoHash.isNullOrBlank() ||
            url.isMagnetLink() ||
            externalUrl.isMagnetLink() ||
            url.isTorrentSchemeUrl() ||
            externalUrl.isTorrentSchemeUrl()
        )

    val isCachedDebridTorrentStream: Boolean
        get() = isTorrentStream && debridCacheStatus?.state == StreamDebridCacheState.CACHED

    val needsLocalDebridResolve: Boolean
        get() = isTorrentStream && playableDirectUrl == null

    val p2pInfoHash: String?
        get() = infoHash.normalizedInfoHash()
            ?: clientResolve?.infoHash.normalizedInfoHash()
            ?: torrentMagnetUri.extractBtihInfoHash()
            ?: torrentSchemeUri.extractTorrentSchemeInfoHash()

    val p2pFileIdx: Int?
        get() = fileIdx ?: torrentSchemeUri.extractTorrentSchemeFileIdx()

    val p2pTrackers: List<String>
        get() = sources
            .asSequence()
            .filter { it.startsWith("tracker:") }
            .map { it.removePrefix("tracker:").trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .toList()

    val isAddonDebridCandidate: Boolean
        get() = isInstalledAddonStream && (needsLocalDebridResolve || isDirectDebridStream)

    val hasPlayableSource: Boolean
        get() = url != null || infoHash != null || externalUrl != null || clientResolve != null
}

data class StreamBadge(
    val name: String,
    val imageURL: String = "",
    val tagColor: String = "",
    val tagStyle: String = "",
    val textColor: String = "",
    val borderColor: String = "",
)

fun normalizeStreamType(raw: String?): String? =
    raw?.trim()?.lowercase()?.takeIf { it.isNotBlank() }

private fun String?.isMagnetLink(): Boolean =
    this?.trimStart()?.startsWith("magnet:", ignoreCase = true) == true

private fun String?.isTorrentSchemeUrl(): Boolean =
    this?.trimStart()?.startsWith("torrent://", ignoreCase = true) == true

private fun String?.extractTorrentSchemeInfoHash(): String? {
    val raw = this?.trimStart()?.takeIf { it.isTorrentSchemeUrl() } ?: return null
    return raw.removeRange(0, "torrent://".length)
        .substringBefore('/')
        .substringBefore('?')
        .trim()
        .takeIf { it.isValidInfoHash() }
}

private fun String?.extractTorrentSchemeFileIdx(): Int? {
    val raw = this?.trimStart()?.takeIf { it.isTorrentSchemeUrl() } ?: return null
    val path = raw.removeRange(0, "torrent://".length).substringBefore('?')
    if ('/' !in path) return null
    return path.substringAfter('/')
        .trim()
        .takeIf { segment -> segment.isNotEmpty() && segment.all { it.isDigit() } }
        ?.toIntOrNull()
}

private fun String.isValidInfoHash(): Boolean =
    (length == 40 && all { it in '0'..'9' || it.lowercaseChar() in 'a'..'f' }) ||
        (length == 32 && all { it in '2'..'7' || it.lowercaseChar() in 'a'..'z' })

private fun String?.normalizedInfoHash(): String? =
    this
        ?.trim()
        ?.takeIf { it.isNotEmpty() }

private fun String?.extractBtihInfoHash(): String? {
    val raw = this?.trim()?.takeIf { it.startsWith("magnet:", ignoreCase = true) } ?: return null
    val marker = "btih:"
    val markerIndex = raw.indexOf(marker, ignoreCase = true)
    if (markerIndex < 0) return null
    val start = markerIndex + marker.length
    val end = raw.indexOf('&', start).takeIf { it >= 0 } ?: raw.length
    return raw.substring(start, end)
        .trim()
        .takeIf { it.isNotEmpty() }
}

fun StreamItem.isSelectableForPlayback(debridEnabled: Boolean): Boolean =
    playableDirectUrl != null ||
        shouldOpenExternally ||
        (AppFeaturePolicy.p2pEnabled && needsLocalDebridResolve && p2pInfoHash != null) ||
        (debridEnabled && isAddonDebridCandidate)

data class StreamBehaviorHints(
    val bingeGroup: String? = null,
    val notWebReady: Boolean = false,
    val videoHash: String? = null,
    val videoSize: Long? = null,
    val filename: String? = null,
    val proxyHeaders: StreamProxyHeaders? = null,
    val morrowCheck: String? = null,
    val seekable: Boolean? = null,
    val morrowSlow: Boolean? = null,
    val morrowSpeedMBps: Double? = null,
    /** Same file on a host that supports byte ranges; the player moves there to seek. */
    val morrowSeekUrl: String? = null,
)

data class StreamProxyHeaders(
    val request: Map<String, String>? = null,
    val response: Map<String, String>? = null,
)

enum class StreamDebridCacheState {
    CHECKING,
    CACHED,
    NOT_CACHED,
    UNKNOWN,
}

data class StreamDebridCacheStatus(
    val providerId: String,
    val providerName: String,
    val state: StreamDebridCacheState,
    val cachedName: String? = null,
    val cachedSize: Long? = null,
)

data class StreamClientResolve(
    val type: String? = null,
    val infoHash: String? = null,
    val fileIdx: Int? = null,
    val magnetUri: String? = null,
    val sources: List<String> = emptyList(),
    val torrentName: String? = null,
    val filename: String? = null,
    val mediaType: String? = null,
    val mediaId: String? = null,
    val mediaOnlyId: String? = null,
    val title: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val service: String? = null,
    val serviceIndex: Int? = null,
    val serviceExtension: String? = null,
    val isCached: Boolean? = null,
    val stream: StreamClientResolveStream? = null,
) {
    val isDirectDebridCandidate: Boolean
        get() = type.equals("debrid", ignoreCase = true) &&
            !service.isNullOrBlank() &&
            isCached == true
}

data class StreamClientResolveStream(
    val raw: StreamClientResolveRaw? = null,
)

data class StreamClientResolveRaw(
    val torrentName: String? = null,
    val filename: String? = null,
    val size: Long? = null,
    val folderSize: Long? = null,
    val tracker: String? = null,
    val indexer: String? = null,
    val network: String? = null,
    val parsed: StreamClientResolveParsed? = null,
)

data class StreamClientResolveParsed(
    val rawTitle: String? = null,
    val parsedTitle: String? = null,
    val year: Int? = null,
    val resolution: String? = null,
    val seasons: List<Int> = emptyList(),
    val episodes: List<Int> = emptyList(),
    val quality: String? = null,
    val hdr: List<String> = emptyList(),
    val codec: String? = null,
    val audio: List<String> = emptyList(),
    val channels: List<String> = emptyList(),
    val languages: List<String> = emptyList(),
    val group: String? = null,
    val network: String? = null,
    val edition: String? = null,
    val duration: Long? = null,
    val bitDepth: String? = null,
    val extended: Boolean? = null,
    val theatrical: Boolean? = null,
    val remastered: Boolean? = null,
    val unrated: Boolean? = null,
)

data class AddonStreamGroup(
    val addonName: String,
    val addonId: String,
    val streams: List<StreamItem>,
    val isLoading: Boolean = false,
    val error: String? = null,
    val sourceCategories: Set<String> = emptySet(),
)

enum class StreamsEmptyStateReason {
    NoAddonsInstalled,
    NoCompatibleAddons,
    NoStreamsFound,
    StreamFetchFailed,
}

data class StreamsUiState(
    val requestToken: String? = null,
    /** Animation title that isn't anime: the Cartoons filter is offered only then. */
    val isCartoonTitle: Boolean = false,
    val autoPlayDecided: Boolean = false,
    val groups: List<AddonStreamGroup> = emptyList(),
    val activeAddonIds: Set<String> = emptySet(),
    val selectedFilter: String? = null,
    val isAnyLoading: Boolean = false,
    val emptyStateReason: StreamsEmptyStateReason? = null,
    val autoPlayStream: StreamItem? = null,
    val autoPlayCandidates: List<StreamItem> = emptyList(),
    val isDirectAutoPlayFlow: Boolean = false,
    val showDirectAutoPlayOverlay: Boolean = false,
    val overlayMessage: String? = null,
    /** Providers held back until "Load more providers" (12 per batch). */
    val deferredProviderIds: Set<String> = emptySet(),
    /** Provider id -> "movies" | "anime" section. */
    val providerSections: Map<String, String> = emptyMap(),
) {
    val filteredGroups: List<AddonStreamGroup>
        get() = if (selectedFilter == null) groups
                else if (selectedFilter.startsWith("category:"))
                    groups.filter { it.matchesSourceCategory(selectedFilter.removePrefix("category:")) }
                else if (selectedFilter.startsWith("provider-name:"))
                    groups.filter { "provider-name:" + providerDisplayName(it.addonName).lowercase() == selectedFilter }
                else groups.filter { it.addonId == selectedFilter }

    val allStreams: List<StreamItem>
        get() = filteredGroups.flatMap { it.streams }

    val hasAnyStreams: Boolean
        get() = groups.any { it.streams.isNotEmpty() }
}

/** True for Hindi-dub providers, or groups whose streams are labelled Hindi. */
internal fun AddonStreamGroup.isHindiGroup(): Boolean =
    com.nuvio.app.features.player.prefersHindiAudio(addonName, addonId) ||
        (streams.isNotEmpty() && streams.count { stream ->
            listOfNotNull(stream.name, stream.title).any { HINDI_STREAM_WORD.containsMatchIn(it) }
        } * 2 >= streams.size)

private val HINDI_STREAM_WORD = Regex("\\bhindi\\b",RegexOption.IGNORE_CASE)
private val HINDI_STREAM_TAG = Regex("\\bhindi\\b|\\[HI]|\\bhin\\b", RegexOption.IGNORE_CASE)
private val LANGUAGE_SEPARATORS = Regex("[,;|/\\s()\\[\\]{}]+")

/** A link with Hindi audio: declared by the provider, or labelled Hindi / [HI] (multi-audio included). */
internal fun StreamItem.isHindiStream(): Boolean =
    declaredAudioLanguage?.split(LANGUAGE_SEPARATORS)?.any { token ->
        token.equals("hi", true) || token.equals("hin", true) || token.equals("hindi", true)
    } == true ||
        listOfNotNull(name, title, description).any { HINDI_STREAM_TAG.containsMatchIn(it) }

/** 2 = Hindi-dub provider, 1 = has some Hindi links, 0 = none. */
internal fun AddonStreamGroup.hindiTier(): Int = when {
    isHindiGroup() -> 2
    streams.any { it.isHindiStream() } -> 1
    else -> 0
}

/** Every link this provider gave can't seek (and has no seekable copy of the same file). */
internal fun AddonStreamGroup.onlyNoSeekLinks(): Boolean =
    streams.isNotEmpty() && streams.all { it.isKnownUnseekable() && it.behaviorHints.morrowSeekUrl == null }

/**
 * The order providers are shown in: providers with seekable links first, Hindi before the rest;
 * providers whose every link is "No seek" go to the bottom (Hindi first there too).
 * Stable, so the order within each tier is kept.
 */
internal fun List<AddonStreamGroup>.hindiFirstNoSeekLast(): List<AddonStreamGroup> =
    sortedWith(
        compareBy<AddonStreamGroup>(
            { if (it.onlyNoSeekLinks()) 1 else 0 },
            { if (it.streams.isNotEmpty() || it.isLoading) -it.hindiTier() else 0 },
        ),
    )
