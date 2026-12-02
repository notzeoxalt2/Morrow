package com.nuvio.app.features.player

internal val PlayerScreenRuntime.contentLanguage: String?
    get() {
        val metadata = listOfNotNull(metaUiState.meta, playerMeta).filter {
            it.id == parentMetaId && it.type == parentMetaType
        }
        return metadata.firstNotNullOfOrNull { normalizeLanguageCode(it.language) }
            ?: normalizeLanguageCode(args.contentLanguage)
            ?: metadata.firstNotNullOfOrNull { countryToLanguageCode(it.country) }
    }

internal val PlayerScreenRuntime.preferredAudioLanguageTargets: List<String>
    get() = sourcePreferredAudioTargets(
        providerName = activeProviderName,
        providerAddonId = activeProviderAddonId,
        fallback = resolvePreferredAudioLanguageTargets(
            preferredAudioLanguage = playerSettingsUiState.preferredAudioLanguage,
            secondaryPreferredAudioLanguage = playerSettingsUiState.secondaryPreferredAudioLanguage,
            deviceLanguages = DeviceLanguagePreferences.preferredLanguageCodes(),
            contentOriginalLanguage = contentLanguage,
        ),
        streamTitle = activeStreamTitle,
    )

private val HINDI_FIRST_PROVIDERS = setOf(
    "animesalt", "saltanime", "toonstream", "animedekho", "hindianime", "animeworldindia",
)

private val HINDI_WORD = Regex("\\bhindi\\b", RegexOption.IGNORE_CASE)

/** Hindi-dub providers serve multi-audio streams where Hindi should be the default. */
internal fun prefersHindiAudio(
    providerName: String?,
    providerAddonId: String?,
    streamTitle: String? = null,
): Boolean {
    fun identity(value: String): String = value.lowercase().filter(Char::isLetterOrDigit)
    if (HINDI_WORD.containsMatchIn(streamTitle.orEmpty())) return true
    val name = providerName.orEmpty().substringBefore('·').trim()
        .replace(Regex("\\s+hindi(\\s+dub)?$", RegexOption.IGNORE_CASE), "")
    val id = providerAddonId.orEmpty().substringAfterLast(':')
    return listOf(name, id).any { identity(it) in HINDI_FIRST_PROVIDERS } ||
        HINDI_WORD.containsMatchIn(providerName.orEmpty().substringBefore('·'))
}

internal fun sourcePreferredAudioTargets(
    providerName: String?,
    providerAddonId: String?,
    fallback: List<String>,
    streamTitle: String? = null,
): List<String> = if (prefersHindiAudio(providerName, providerAddonId, streamTitle)) {
    (listOf("hi") + fallback).distinctBy { normalizeLanguageCode(it) ?: it }
} else {
    fallback
}

internal data class AppliedAudioPreferences(
    val controller: PlayerEngineController,
    val languages: List<String>,
    val tracks: List<AudioTrack>,
)

internal fun PlayerScreenRuntime.applyPreferredAudioTrack(targets: List<String>) {
    if (isUserExplicitAudioSelection) return
    val controller = playerController ?: return
    val preferences = AppliedAudioPreferences(
        controller = controller,
        languages = targets,
        tracks = audioTracks.map { it.copy(isSelected = false) },
    )
    if (appliedAudioPreferences != preferences) {
        controller.applyAudioLanguagePreferences(targets)
        if (prefersHindiAudio(activeProviderName, activeProviderAddonId, activeStreamTitle)) {
            val hindiIndex = preferredAudioTrackIndex(audioTracks, listOf("hi"))
            if (hindiIndex != null && audioTracks.none { it.index == hindiIndex && it.isSelected }) {
                controller.selectAudioTrack(hindiIndex)
            }
        }
        appliedAudioPreferences = preferences
        preferredAudioSelectionApplied = false
    } else {
        preferredAudioSelectionApplied = true
    }
}

internal fun PlayerScreenRuntime.restorePersistedAudioPreference(preference: PersistedPlayerTrackPreference) {
    if (audioTracks.isEmpty()) return
    // The user's last explicit audio pick for this series wins, so the next
    // episode keeps the same language; otherwise the source default applies.
    val restoredIndex = findPersistedAudioTrackIndex(audioTracks, preference)
    if (restoredIndex < 0) return
    playerController?.selectAudioTrack(restoredIndex)
    selectedAudioIndex = restoredIndex
    isUserExplicitAudioSelection = true
    preferredAudioSelectionApplied = true
}

internal fun PlayerScreenRuntime.refreshAudioTracksIfChanged() {
    if (playbackSnapshot.isLoading) return
    val controller = playerController ?: return
    if (!preferredAudioSelectionApplied || controller.getAudioTracks() != audioTracks) {
        refreshTracks()
    }
}
