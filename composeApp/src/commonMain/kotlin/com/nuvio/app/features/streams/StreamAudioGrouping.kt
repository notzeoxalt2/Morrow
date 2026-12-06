package com.nuvio.app.features.streams

internal enum class StreamAudioGroup(val label: String) {
    SUB("SUB"), DUB("DUB"), MULTI_AUDIO("Multi-audio"), OTHER("Other streams"),
}

private val multiAudioPattern = Regex("\\b(?:multi[ -]?audio|dual[ -]?audio)\\b", RegexOption.IGNORE_CASE)
private val subPattern = Regex("\\[(?:SUB|HSUB|S-SUB|H-SUB)\\]|\\b(?:Japanese|English|hard|soft)[ -]?sub(?:bed|titles)?\\b", RegexOption.IGNORE_CASE)
private val dubPattern = Regex("\\[DUB\\]|\\b(?:English|Hindi|Tamil|Telugu|Kannada|Malayalam|German|French|Spanish|Portuguese)[ -]?dub(?:bed)?\\b", RegexOption.IGNORE_CASE)

internal fun StreamItem.audioGroup(): StreamAudioGroup {
    val text = listOfNotNull(name, title, description).joinToString(" ")
    val sub = subPattern.containsMatchIn(text)
    val dub = dubPattern.containsMatchIn(text)
    return when {
        multiAudioPattern.containsMatchIn(text) || (sub && dub) -> StreamAudioGroup.MULTI_AUDIO
        sub -> StreamAudioGroup.SUB
        dub -> StreamAudioGroup.DUB
        else -> StreamAudioGroup.OTHER
    }
}

private val hindiLanguageSeparators = Regex("[,;|/\\s()\\[\\]{}]+")

private val preferredLanguageCodes = setOf("en", "eng", "english", "hi", "hin", "hindi", "und", "mul", "multi", "original", "orig", "vo")
private val preferredLanguageText = Regex("\\b(?:english|hindi|original|multi(?:[ -]?audio)?|dual[ -]?audio)\\b|\\[(?:EN|HI)\\]", RegexOption.IGNORE_CASE)

/** True when a provider declares only languages other than English/Hindi (e.g. Korean, French). */
internal fun StreamItem.isOtherLanguageStream(): Boolean {
    val codes = declaredAudioLanguage
        ?.split(hindiLanguageSeparators)
        ?.map { it.substringBefore('-').substringBefore('_').lowercase() }
        ?.filter { it.isNotBlank() }
        .orEmpty()
    if (codes.isEmpty() || codes.any { it in preferredLanguageCodes }) return false
    val text = listOfNotNull(name, title, description).joinToString(" ")
    return !preferredLanguageText.containsMatchIn(text)
}

/** Prefix Hindi only when the provider declares a Hindi audio language. */
internal fun StreamItem.displayStreamLabel(): String {
    val declaredHindi = declaredAudioLanguage
        ?.split(hindiLanguageSeparators)
        .orEmpty()
        .any { token -> token.substringBefore('-').substringBefore('_').equals("hi", true) ||
            token.substringBefore('-').substringBefore('_').equals("hin", true) ||
            token.substringBefore('-').substringBefore('_').equals("hindi", true) }
    // Providers sometimes already prefix "(Hindi)" (even twice); show it exactly once.
    val base = streamLabel.trimStart().replace(repeatedHindiPrefix, "")
    val alreadyTagged = base.length != streamLabel.trimStart().length
    return if (declaredHindi || alreadyTagged) "(Hindi) $base" else streamLabel
}

private val repeatedHindiPrefix = Regex("^(?:\\(Hindi\\)\\s*)+", RegexOption.IGNORE_CASE)


/** One visual provider section, even if profile sync contains duplicate instances. */
internal fun List<AddonStreamGroup>.providerSections(
    allGroupsForLinkDetection: List<AddonStreamGroup> = this,
): List<AddonStreamGroup> =
    groupBy { providerDisplayName(it.addonName).lowercase() }.map { (name, groups) ->
        AddonStreamGroup(
            addonName = providerDisplayName(groups.first().addonName),
            addonId = "provider-name:$name",
            streams = groups.flatMap { it.streams }.distinctBy {
                // Ignore only the repository wrapper. Different external players,
                // subtitles, headers or source metadata remain selectable.
                it.copy(
                    addonName = "",
                    addonId = "",
                    addonLogo = null,
                    sameLinkAlsoOn = emptyList(),
                    sameTorrentAlsoOn = emptyList(),
                )
            }.sortedForGroupedDisplay(),
            isLoading = groups.any { it.isLoading },
            error = groups.firstNotNullOfOrNull { it.error },
            sourceCategories = groups.flatMap { it.sourceCategories }.toSet(),
        )
    }.let { sections -> markExactCrossProviderLinks(sections, allGroupsForLinkDetection) }
        .sortedWith(
            compareBy<AddonStreamGroup>(
                // Providers that only return Korean/other-language streams go below English/Hindi ones.
                { group -> group.streams.isNotEmpty() && group.streams.all { it.isOtherLanguageStream() } },
                { it.addonName.lowercase() },
            ),
        )

/** Keep the user's preferred anime sources at the front of both chips and results. */
internal fun List<AddonStreamGroup>.sortedForProviderView(selectedFilter: String?): List<AddonStreamGroup> =
    sortedWith(compareBy<AddonStreamGroup>(
        // No-seek-only providers at the bottom, Hindi dubs on top.
        { if (it.onlyNoSeekLinks()) 1 else 0 },
        { if (it.streams.isNotEmpty() || it.isLoading) -it.hindiTier() else 0 },
    ).thenBy { group ->
        if (selectedFilter != "category:anime" || !group.matchesSourceCategory("anime")) {
            2
        } else {
            when (providerDisplayName(group.addonName).substringBefore(" · ").trim().lowercase()) {
                "animesalt", "animesalt hindi dub" -> 0
                "hianime" -> 1
                else -> 2
            }
        }
    }.thenBy { providerDisplayName(it.addonName).lowercase() })

internal enum class StreamListStatus { Loading, Empty, Results }

/** Other categories can still be fetching after this filter has finished. */
internal fun StreamsUiState.streamListStatus(): StreamListStatus {
    val selectedGroups = filteredGroups
    return when {
        selectedGroups.any { it.streams.isNotEmpty() || it.isLoading } -> StreamListStatus.Results
        groups.isEmpty() && isAnyLoading -> StreamListStatus.Loading
        else -> StreamListStatus.Empty
    }
}

/** Keep provider attribution intact while identifying a shared media path. */
private fun markExactCrossProviderLinks(
    groups: List<AddonStreamGroup>,
    allGroupsForLinkDetection: List<AddonStreamGroup>,
): List<AddonStreamGroup> {
    data class MediaOrigin(val provider: String, val server: String)

    val providersByMediaPath = allGroupsForLinkDetection.flatMap { group ->
        group.streams.mapNotNull { stream ->
            stream.duplicateMediaUrlKey()?.let {
                it to MediaOrigin(
                    provider = providerDisplayName(stream.playbackProviderName),
                    server = stream.streamLabel,
                )
            }
        }
    }.groupBy({ it.first }, { it.second })
        .mapValues { (_, origins) ->
            origins.distinctBy { "${it.provider.lowercase()}|${it.server.lowercase()}" }
        }
    val providersByTorrent = allGroupsForLinkDetection.flatMap { group ->
        group.streams.mapNotNull { stream ->
            stream.duplicateTorrentKey()?.let { it to providerDisplayName(stream.playbackProviderName) }
        }
    }.groupBy({ it.first }, { it.second })
        .mapValues { (_, names) -> names.distinctBy(String::lowercase) }

    return groups.map { group ->
        group.copy(streams = group.streams.map { stream ->
            val sourceProviderName = providerDisplayName(stream.playbackProviderName)
            val otherOrigins = stream.duplicateMediaUrlKey()
                ?.let(providersByMediaPath::get)
                .orEmpty()
                .filterNot {
                    it.provider.equals(sourceProviderName, ignoreCase = true) &&
                        it.server.equals(stream.streamLabel, ignoreCase = true)
                }
                .map { origin ->
                    if (origin.provider.equals(sourceProviderName, ignoreCase = true)) {
                        "${origin.provider} · ${origin.server}"
                    } else {
                        origin.provider
                    }
                }
                .distinctBy(String::lowercase)
            val otherTorrentProviders = stream.duplicateTorrentKey()
                ?.let(providersByTorrent::get)
                .orEmpty()
                .filterNot { it.equals(sourceProviderName, ignoreCase = true) }
                .distinctBy(String::lowercase)
            stream.copy(
                sameLinkAlsoOn = otherOrigins,
                sameTorrentAlsoOn = otherTorrentProviders,
            )
        })
    }
}

/** The info hash identifies the same torrent release, not necessarily the same selected file. */
private fun StreamItem.duplicateTorrentKey(): String? =
    p2pInfoHash?.trim()?.lowercase()?.takeIf(String::isNotBlank)

private val signedUrlAuthQueryKeys = setOf(
    "token", "access_token", "auth", "auth_key", "authorization", "signature", "sig",
    "expires", "expire", "exp", "policy", "key-pair-id", "hdnts", "hdnea",
    "x-amz-algorithm", "x-amz-credential", "x-amz-date", "x-amz-expires",
    "x-amz-security-token", "x-amz-signature", "x-amz-signedheaders",
    "se", "sp", "spr", "sv", "sr", "st", "si", "sip", "skoid", "sktid",
    "skt", "ske", "sks", "skv", "rscc", "rscd", "rsce", "rscl", "rsct",
)

/**
 * CDN auth query values rotate per request. Ignore only known signing fields so the same
 * episode URL still matches, while meaningful query values such as episode/quality remain.
 */
private fun StreamItem.duplicateMediaUrlKey(): String? {
    val rawUrl = playableDirectUrl?.substringBefore('#')?.takeIf(String::isNotBlank) ?: return null
    val match = Regex("^([a-z][a-z0-9+.-]*://)([^/?#]+)([^?#]*)(?:\\?([^#]*))?$", RegexOption.IGNORE_CASE)
        .matchEntire(rawUrl)
        ?: return rawUrl
    val meaningfulQuery = match.groupValues[4]
        .split('&')
        .filter(String::isNotBlank)
        .filterNot { part -> part.substringBefore('=').lowercase() in signedUrlAuthQueryKeys }
        .sorted()
        .joinToString("&")
    return buildString {
        append(match.groupValues[1].lowercase())
        append(match.groupValues[2].lowercase())
        append(match.groupValues[3])
        if (meaningfulQuery.isNotEmpty()) append('?').append(meaningfulQuery)
    }
}

internal fun StreamItem.serverDisplayKey(): String = streamLabel.lowercase()
    .replace(Regex("""\[(?:sub|dub|hsub|s-sub|h-sub)\]"""), "")
    .replace(Regex("""\b(?:japanese sub|english dub|hindi dub|tamil dub|telugu dub|kannada dub|malayalam dub|\d{3,4}p|4k|8k|auto)\b"""), "")
    .replace(Regex("""[|·:/\-]+\s*$"""), "")
    .replace(Regex("""\s+"""), " ").trim()
