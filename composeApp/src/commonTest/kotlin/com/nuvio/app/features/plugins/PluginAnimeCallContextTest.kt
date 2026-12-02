package com.nuvio.app.features.plugins

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PluginAnimeCallContextTest {
    @Test
    fun `title aliases keep preferred title first and exclude duplicate and ID values`() {
        assertEquals(
            listOf("Re:Zero Season 2", "Re:Zero", "Re:Zero kara Hajimeru Isekai Seikatsu"),
            resolvePluginAnimeTitleAliases(
                preferredTitle = " Re:Zero Season 2 ",
                aliases = listOf(
                    "re zero season 2",
                    "Re:Zero",
                    "anilist:12345",
                    "Re:Zero kara Hajimeru Isekai Seikatsu",
                ),
            ),
        )
    }

    @Test
    fun `aliases are optional and do not change installment episode coordinates`() {
        val context = buildPluginAnimeCallContext(
            isAnimeRequest = true,
            numbering = "anilist-entry",
            season = 4,
            episode = 1,
            absoluteEpisode = 52,
            title = "Tokyo Revengers: Tenjiku Arc",
            seriesMalId = 142853,
            episodeMalId = null,
            mappedAniListId = 163329,
            mappedEnglishTitle = "Tokyo Revengers Season 3",
            entryEpisode = 13,
            titleAliases = listOf("Tokyo Revengers", "Tokyo Revengers: Tenjiku Arc"),
        )

        assertEquals("1", context["animeSeasonEpisode"])
        assertEquals("4", context["animeSeason"])
        assertEquals("52", context["animeEpisodeAbsolute"])
        assertEquals("13", context["animeEpisode"])
        assertEquals("Tokyo Revengers: Tenjiku Arc", context["animeTitle"])
        assertEquals(
            listOf("Tokyo Revengers: Tenjiku Arc", "Tokyo Revengers"),
            Json.parseToJsonElement(context.getValue("animeTitleAliases"))
                .jsonArray.map { it.jsonPrimitive.content },
        )

        val legacy = buildPluginAnimeCallContext(
            isAnimeRequest = true,
            numbering = "season-local",
            season = 1,
            episode = 2,
            absoluteEpisode = null,
            title = "Naruto",
            seriesMalId = null,
            episodeMalId = null,
            mappedAniListId = null,
            mappedEnglishTitle = null,
        )
        assertEquals("2", legacy["animeEpisode"])
        assertEquals(
            listOf("Naruto"),
            Json.parseToJsonElement(legacy.getValue("animeTitleAliases"))
                .jsonArray.map { it.jsonPrimitive.content },
        )
        assertTrue(buildPluginAnimeCallContext(
            isAnimeRequest = false,
            numbering = "season-local",
            season = 1,
            episode = 2,
            absoluteEpisode = null,
            title = "Naruto",
            seriesMalId = null,
            episodeMalId = null,
            mappedAniListId = null,
            mappedEnglishTitle = null,
            titleAliases = listOf("Naruto"),
        ).isEmpty())
    }
}
