package com.nuvio.app.features.plugins

import com.nuvio.app.features.addons.httpGetText
import com.nuvio.app.features.anime.AniListMediaItem
import com.nuvio.app.features.anime.AniListTitle
import com.nuvio.app.features.anime.AniZipResponse
import com.nuvio.app.features.anime.buildAniListEpisodeCrosswalks
import com.nuvio.app.features.anime.resolveAniListEpisodeCrosswalk
import com.nuvio.app.features.anime.verifiedAbsoluteEpisodeNumber
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.tmdb.TmdbService
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class OnePieceLiveCrosswalkTest {
    @Test
    fun `TMDB One Piece season two episode one matches the real AniZip episode`() = runBlocking {
        assumeTrue("Live crosswalk verification is opt-in", System.getenv("MORROW_LIVE_CROSSWALK") == "1")
        val json = Json { ignoreUnknownKeys = true }
        val tmdb = json.parseToJsonElement(httpGetText(
            "https://api.themoviedb.org/3/tv/37854/season/2?api_key=${TmdbService.DEFAULT_TMDB_API_KEY}",
        )).jsonObject
        val episode = tmdb.getValue("episodes").jsonArray.first().jsonObject
        val video = MetaVideo(id = "s2e1", title = episode.getValue("name").jsonPrimitive.content,
            released = episode.getValue("air_date").jsonPrimitive.content, season = 2, episode = 1)
        val mapping = json.decodeFromString<AniZipResponse>(httpGetText("https://api.ani.zip/mappings?anilist_id=21"))
        val media = AniListMediaItem(id = 21, format = "TV", title = AniListTitle(english = "One Piece"))
        val result = assertNotNull(resolveAniListEpisodeCrosswalk(video, buildAniListEpisodeCrosswalks(listOf(media to mapping))))
        assertEquals(62, result.entryEpisode)
        assertEquals(62, result.verifiedAbsoluteEpisodeNumber(video))
        println("LIVE-CROSSWALK One Piece TMDB S2E1 -> AniList 21 episode ${result.entryEpisode}")
    }
}
