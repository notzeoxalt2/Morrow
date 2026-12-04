package com.nuvio.app.features.player

import com.nuvio.app.features.streams.StreamItem

/** Keeps server/audio labels stable while allowing the next episode's quality to differ. */
internal data class NextEpisodeSourcePreference(
    val providerId: String?, val providerName: String, val streamLabel: String, val bingeGroup: String?,
) {
    val hasIdentity: Boolean get() = !providerId.isNullOrBlank() || providerName.isNotBlank()

    /** True when [group] is the provider the current episode plays from. */
    fun isProviderGroup(group: com.nuvio.app.features.streams.AddonStreamGroup): Boolean =
        if (!providerId.isNullOrBlank()) group.addonId == providerId || group.streams.any { it.addonId == providerId }
        else providerName.isNotBlank() && group.addonName.equals(providerName, ignoreCase = true)

    fun matches(streams: List<StreamItem>): List<StreamItem> {
        val providerStreams = streams.filter { stream ->
        val sameProvider = if (!providerId.isNullOrBlank()) stream.addonId == providerId
            else stream.addonName.equals(providerName, ignoreCase = true)
        sameProvider
        }
        if (providerStreams.isEmpty()) return emptyList()

        // Prefer the same server/audio label. If that server is absent for this episode,
        // stay with the same provider and only auto-switch to a compatible audio variant.
        val label = stableLabel(streamLabel)
        val exactSource = providerStreams.filter { stream ->
            label.isNotBlank() && stableLabel(stream.streamLabel) == label
        }
        if (exactSource.isNotEmpty()) return exactSource.sortedByDescending(::qualityRank)

        val preferredAudio = audioIdentity(streamLabel)
        val compatibleSource = providerStreams.filter { stream ->
            if (preferredAudio.isEmpty()) {
                true
            } else {
                audioIdentity(stream.streamLabel).let { candidateAudio ->
                    candidateAudio.isNotEmpty() && candidateAudio.intersect(preferredAudio).isNotEmpty()
                }
            }
        }
        return compatibleSource.sortedByDescending(::qualityRank)
    }

    private fun qualityRank(stream: StreamItem): Int =
        Regex("""(\d{3,4})p""", RegexOption.IGNORE_CASE).find(stream.streamLabel)?.groupValues?.get(1)?.toIntOrNull() ?: 0
}

private fun stableLabel(value: String): String = value.lowercase()
    .replace(Regex("""\b(?:\d{3,4}p|4k|8k|auto)\b"""), "")
    .replace(Regex("""\b\d+\s+tracks?\b"""), "")
    .trim()
    .replace(Regex("""[|·:/\-]+\s*$"""), "")
    .replace(Regex("""[|·:/\-\[\]()]+"""), " ")
    .replace(Regex("""\s+"""), " ").trim()

private fun audioIdentity(value: String): Set<String> = Regex(
    """\b(?:subtitles?|sub|dubbed|dub|dual[- ]audio|multi[- ]audio|hindi|english|japanese|tamil|telugu|malayalam|bengali|urdu|korean|chinese)\b""",
    RegexOption.IGNORE_CASE,
).findAll(value).map { match ->
    when (match.value.lowercase().replace('-', ' ')) {
        "subtitle", "subtitles" -> "sub"
        "dubbed" -> "dub"
        "dual audio", "multi audio" -> "multi"
        else -> match.value.lowercase()
    }
}.toSet()
