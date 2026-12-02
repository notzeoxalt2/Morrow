package com.nuvio.app.features.player

import androidx.compose.ui.Modifier
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PlayerSourceAudioRuntimeTest {
    @Test
    fun animeSaltRuntimeSelectsHindiWhenAnAvailableTrackDeclaresHindi() {
        val tracks = listOf(
            AudioTrack(index = 2, id = "jpn", label = "Japanese", language = "jpn"),
            AudioTrack(index = 7, id = "hin", label = "Hindi", language = "hin"),
            AudioTrack(index = 9, id = "eng", label = "English", language = "eng"),
        )
        val controller = RecordingController(tracks)
        val runtime = runtime("AnimeSalt", tracks, controller)

        runtime.applyPreferredAudioTrack(runtime.preferredAudioLanguageTargets)

        assertEquals("hi", controller.languageTargets.single().first())
        assertEquals(listOf(7), controller.selectedIndices)
    }

    @Test
    fun saltAnimeRuntimeDoesNotSelectAnUnmatchedTrackWhenHindiIsUnavailable() {
        val tracks = listOf(
            AudioTrack(index = 2, id = "jpn", label = "Japanese", language = "jpn"),
            AudioTrack(index = 9, id = "eng", label = "English", language = "eng"),
        )
        val controller = RecordingController(tracks)
        val runtime = runtime("SaltAnime", tracks, controller)

        runtime.applyPreferredAudioTrack(runtime.preferredAudioLanguageTargets)

        assertEquals("hi", controller.languageTargets.single().first())
        assertTrue(controller.selectedIndices.isEmpty(), "No Hindi track is available to select")
    }

    private fun runtime(
        providerName: String,
        tracks: List<AudioTrack>,
        controller: RecordingController,
    ) = PlayerScreenRuntime(
        PlayerScreenArgs(
            profileId = 1,
            title = "Local audio preference test",
            sourceUrl = "http://127.0.0.1/test.mp4",
            sourceAudioUrl = null,
            sourceHeaders = emptyMap(),
            sourceResponseHeaders = emptyMap(),
            streamType = "mp4",
            providerName = providerName,
            streamTitle = "Generated dual-audio clip",
            streamSubtitle = null,
            initialBingeGroup = null,
            pauseDescription = null,
            onBack = {},
            onOpenInExternalPlayer = null,
            onOpenExternalUrl = null,
            modifier = Modifier,
            logo = null,
            poster = null,
            background = null,
            seasonNumber = null,
            episodeNumber = null,
            episodeTitle = null,
            episodeThumbnail = null,
            contentType = "movie",
            videoId = "local-audio-preference-test",
            parentMetaId = "local-audio-preference-test",
            parentMetaType = "movie",
            providerAddonId = null,
            torrentInfoHash = null,
            torrentFileIdx = null,
            torrentFilename = null,
            torrentTrackers = emptyList(),
            initialPositionMs = 0L,
            initialProgressFraction = null,
        ),
    ).apply {
        playerController = controller
        audioTracks = tracks
        playbackSnapshot = PlayerPlaybackSnapshot(isLoading = false, isPlaying = true)
    }

    private class RecordingController(private val tracks: List<AudioTrack>) : PlayerEngineController {
        val languageTargets = mutableListOf<List<String>>()
        val selectedIndices = mutableListOf<Int>()

        override fun play() = Unit
        override fun pause() = Unit
        override fun seekTo(positionMs: Long) = Unit
        override fun seekBy(offsetMs: Long) = Unit
        override fun retry() = Unit
        override fun setPlaybackSpeed(speed: Float) = Unit
        override fun getAudioTracks() = tracks
        override fun getSubtitleTracks() = emptyList<SubtitleTrack>()
        override fun applyAudioLanguagePreferences(languages: List<String>) {
            languageTargets += languages
        }
        override fun selectAudioTrack(index: Int) {
            selectedIndices += index
        }
        override fun selectSubtitleTrack(index: Int) = Unit
        override fun setSubtitleUri(url: String) = Unit
        override fun clearExternalSubtitle() = Unit
        override fun clearExternalSubtitleAndSelect(trackIndex: Int) = Unit
    }
}
