package com.nuvio.app.features.player

import com.nuvio.app.features.streams.StreamItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlayerSourceAudioPreferenceTest {
    @Test
    fun saltSourcesPreferHindiAndKeepTheNormalFallbacks() {
        val fallback = listOf("ja", "en")
        assertEquals(listOf("hi", "ja", "en"), sourcePreferredAudioTargets("AnimeSalt", null, fallback))
        assertEquals(listOf("hi", "ja", "en"), sourcePreferredAudioTargets("SaltAnime · Morrow Anime X1", null, fallback))
        assertEquals(listOf("hi", "ja", "en"), sourcePreferredAudioTargets("Unknown", "plugin:https://example.invalid:animesalt", fallback))
        assertEquals(fallback, sourcePreferredAudioTargets("Other provider", null, fallback))
        assertFalse(prefersHindiAudio("Animesalt imitation", null))
        assertTrue(prefersHindiAudio("AnimeSalt Hindi Dub", null))
        val grouped = StreamItem(sourceName = "AnimeSalt", addonName = "Morrow Anime X1", addonId = "plugin-repo:example")
        assertEquals("AnimeSalt", grouped.playbackProviderName)
        assertEquals(listOf("hi", "ja", "en"), sourcePreferredAudioTargets(grouped.playbackProviderName, grouped.addonId, fallback))
        val regularAddon = StreamItem(sourceName = "AnimeSalt", addonName = "Other addon", addonId = "addon:example")
        assertEquals("Other addon", regularAddon.playbackProviderName)
    }

    @Test
    fun preferredTrackUsesLanguagePriorityAndRecognizesThreeLetterCodes() {
        val tracks = listOf(
            AudioTrack(index = 2, id = "a", label = "Japanese (Stereo, AAC)", language = "jpn"),
            AudioTrack(index = 7, id = "b", label = "Hindi (Stereo, AAC)", language = "hin"),
            AudioTrack(index = 9, id = "c", label = "English (Stereo, AAC)", language = "eng"),
        )

        assertEquals(7, preferredAudioTrackIndex(tracks, listOf("hi", "ja", "en")))
        assertEquals(9, preferredAudioTrackIndex(tracks, listOf("fr", "en", "ja")))
        assertNull(preferredAudioTrackIndex(tracks, listOf("fr")))
    }
}
