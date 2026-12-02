package com.nuvio.app.features.streams
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StreamAudioGroupingTest {
    private fun stream(
        name: String,
        provider: String = "Miruro",
        description: String? = null,
        url: String? = null,
    ) = StreamItem(name = name, addonName = provider, addonId = provider, description = description, url = url)
    @Test fun eachProviderAppearsOnceWithServerSubDubPairs() {
        val sections = listOf(
            AddonStreamGroup("Miruro", "old", listOf(stream("HD-2 [DUB]"), stream("HD-1 [SUB]"))),
            AddonStreamGroup("Miruro", "new", listOf(stream("HD-1 [DUB]"), stream("HD-2 [SUB]"))),
        ).providerSections()
        assertEquals(1, sections.size)
        assertEquals(listOf("HD-1 [SUB]", "HD-1 [DUB]", "HD-2 [SUB]", "HD-2 [DUB]"), sections.single().streams.map { it.name })
    }
    @Test fun duplicateProviderFilterIncludesBothInstances() {
        val groups = listOf(AddonStreamGroup("Miruro", "a", emptyList()), AddonStreamGroup("Miruro", "b", emptyList()))
        assertEquals(groups, StreamsUiState(groups = groups, selectedFilter = "provider-name:miruro").filteredGroups)
    }
    @Test fun multiAudioIsSeparateFromDubAndSub() {
        assertEquals(StreamAudioGroup.MULTI_AUDIO, stream("Dual-Audio [SUB] [DUB]").audioGroup())
        assertEquals(StreamAudioGroup.MULTI_AUDIO, stream("Multi-Audio").audioGroup())
    }
    @Test fun languageCodeAndSubtitleAvailabilityDoNotImplyDubOrSub() {
        assertEquals(StreamAudioGroup.OTHER, stream("Reacher", description = "1080p • en").audioGroup())
        assertEquals(StreamAudioGroup.OTHER, stream("Subtitle Collection").audioGroup())
    }
    @Test fun declaredHindiAudioGetsVisiblePrefixWithoutClaimingDecodedTrack() {
        val hindi = stream("MyStream · Multi-Audio").copy(declaredAudioLanguage = "hi,en")
        val english = stream("Another Server").copy(declaredAudioLanguage = "en")

        assertEquals("(Hindi) MyStream · Multi-Audio", hindi.displayStreamLabel())
        assertEquals("hi,en", hindi.declaredAudioLanguage)
        assertEquals("Another Server", english.displayStreamLabel())
    }

    @Test fun hindiLanguageVariantsAreRecognizedAndExistingPrefixIsNotDuplicated() {
        assertEquals("(Hindi) Server", stream("Server").copy(declaredAudioLanguage = "hin-IN").displayStreamLabel())
        assertEquals("(Hindi) Server", stream("(Hindi) Server").copy(declaredAudioLanguage = "Hindi").displayStreamLabel())
        assertEquals("Hindi Hindi Movie", stream("Hindi Hindi Movie").displayStreamLabel())
    }
    @Test fun qualityIsDescendingWithinProvider() {
        // Highest quality first within a provider (user preference), then audio/server.
        val ordered = listOf(stream("[DUB] 2160p"), stream("[SUB] 720p"), stream("[SUB] 1440p"), stream("[SUB] 1080p")).sortedForGroupedDisplay()
        assertEquals(listOf("[DUB] 2160p", "[SUB] 1440p", "[SUB] 1080p", "[SUB] 720p"), ordered.map { it.name })
    }
    @Test fun loadingProviderRemainsOneSectionAndIdenticalRowsDeduplicate() {
        val sub = stream("HD-1 [SUB]")
        val sections = listOf(AddonStreamGroup("Miruro", "a", listOf(sub)), AddonStreamGroup("Miruro", "b", listOf(sub), isLoading = true)).providerSections()
        assertEquals(1, sections.size)
        assertTrue(sections.single().isLoading)
        assertEquals(1, sections.single().streams.size)
    }

    @Test fun differentExternalPlayersAndSubtitleTracksRemainSelectable() {
        val external = stream("Player", "AnimeSalt").copy(externalUrl = "https://player.example/one")
        val second = external.copy(externalUrl = "https://player.example/two")
        val base = stream("Direct", "AnimeSalt", url = "https://cdn.example/video.m3u8")
        val hindi = base.copy(externalSubtitles = listOf(StreamSubtitle("https://example.test/hi.vtt", "hi")))
        val english = base.copy(externalSubtitles = listOf(StreamSubtitle("https://example.test/en.vtt", "en")))
        val sections = listOf(AddonStreamGroup("AnimeSalt", "salt", listOf(external, second, hindi, english)))
            .providerSections()
        assertEquals(4, sections.single().streams.size)
    }

    @Test fun duplicateRepositoryWrappersStillCollapseIdenticalEntries() {
        val first = stream("Player", "AnimeSalt").copy(externalUrl = "https://player.example/one", addonId = "repo-a")
        val second = first.copy(addonId = "repo-b", addonLogo = "https://example.test/logo.png")
        val sections = listOf(AddonStreamGroup("AnimeSalt", "a", listOf(first)), AddonStreamGroup("AnimeSalt", "b", listOf(second)))
            .providerSections()
        assertEquals(1, sections.single().streams.size)
    }

    @Test fun exactMediaLinksAreMarkedAcrossSitesWithoutMergingProviderSections() {
        val url = "https://cdn.example/episode/master.m3u8?token=one"
        val sections = listOf(
            AddonStreamGroup("AnimeSalt", "salt", listOf(stream("MyStream [SUB]", "AnimeSalt", url = url))),
            AddonStreamGroup("Anidap", "anidap", listOf(stream("Nero [SUB]", "Anidap", url = url))),
        ).providerSections()

        assertEquals(listOf("Anidap", "AnimeSalt"), sections.map { it.addonName })
        assertEquals(listOf("AnimeSalt"), sections.first { it.addonName == "Anidap" }.streams.single().sameLinkAlsoOn)
        assertEquals(listOf("Anidap"), sections.first { it.addonName == "AnimeSalt" }.streams.single().sameLinkAlsoOn)
    }

    @Test fun signedLinksWithRotatingAuthTokensAreMarkedAsTheSameMedia() {
        val sections = listOf(
            AddonStreamGroup("AnimeSalt", "salt", listOf(stream("MyStream", "AnimeSalt", url = "https://cdn.example/ep.m3u8?token=one"))),
            AddonStreamGroup("Anidap", "anidap", listOf(stream("Nero", "Anidap", url = "https://cdn.example/ep.m3u8?token=two"))),
        ).providerSections()

        assertEquals(listOf("Anidap"), sections.first { it.addonName == "AnimeSalt" }.streams.single().sameLinkAlsoOn)
        assertEquals(listOf("AnimeSalt"), sections.first { it.addonName == "Anidap" }.streams.single().sameLinkAlsoOn)
    }

    @Test fun sharedTorrentHashesAreReportedSeparatelyFromExactMediaLinks() {
        val hash = "0123456789abcdef0123456789abcdef01234567"
        val sections = listOf(
            AddonStreamGroup("AnimeSalt", "salt", listOf(stream("Release A", "AnimeSalt").copy(infoHash = hash))),
            AddonStreamGroup("Anidap", "anidap", listOf(stream("Release B", "Anidap").copy(infoHash = hash.uppercase()))),
        ).providerSections()

        assertTrue(sections.all { it.streams.single().sameLinkAlsoOn.isEmpty() })
        assertEquals(listOf("Anidap"), sections.first { it.addonName == "AnimeSalt" }.streams.single().sameTorrentAlsoOn)
        assertEquals(listOf("AnimeSalt"), sections.first { it.addonName == "Anidap" }.streams.single().sameTorrentAlsoOn)
    }

    @Test fun providerFilterStillDetectsSameLinksFromTheUnfilteredResults() {
        val url = "https://cdn.example/episode/master.m3u8?token=rotating"
        val allGroups = listOf(
            AddonStreamGroup("AnimeSalt", "salt", listOf(stream("MyStream [SUB]", "AnimeSalt", url = url))),
            AddonStreamGroup("Anidap", "anidap", listOf(stream("Nero [SUB]", "Anidap", url = url))),
        )

        val filteredSections = listOf(allGroups.last()).providerSections(allGroups)

        assertEquals(1, filteredSections.size)
        assertEquals(listOf("AnimeSalt"), filteredSections.single().streams.single().sameLinkAlsoOn)
    }

    @Test fun duplicateServerNamesWithinOneProviderAreReported() {
        val url = "https://cdn.example/anime/episode.m3u8?token=rotating"
        val section = listOf(
            AddonStreamGroup(
                "Anikoto",
                "anikoto",
                listOf(
                    stream("HD-1 [SUB]", "Anikoto", url = url),
                    stream("Vidstream-2 [SUB]", "Anikoto", url = url),
                ),
            ),
        ).providerSections().single()

        assertEquals(
            mapOf(
                "HD-1 [SUB]" to listOf("Anikoto · Vidstream-2 [SUB]"),
                "Vidstream-2 [SUB]" to listOf("Anikoto · HD-1 [SUB]"),
            ),
            section.streams.associate { it.streamLabel to it.sameLinkAlsoOn },
        )
    }

    @Test fun repositoryGroupedStreamsKeepPerScraperDuplicateAttribution() {
        val url = "https://cdn.example/shared/episode.m3u8?token=one"
        val repositoryGroup = AddonStreamGroup(
            addonName = "Morrow Anime X1",
            addonId = "plugin-repo:x1",
            streams = listOf(
                stream("MyStream", "Morrow Anime X1", url = url)
                    .copy(addonId = "plugin-repo:x1", sourceName = "AnimeSalt"),
                stream("Nero", "Morrow Anime X1", url = url)
                    .copy(addonId = "plugin-repo:x1", sourceName = "Anidap"),
            ),
        )

        val section = repositoryGroup.let(::listOf).providerSections().single()

        assertEquals("Morrow Anime X1", section.addonName)
        assertEquals(
            mapOf<String, List<String>>(
                "AnimeSalt" to listOf("Anidap"),
                "Anidap" to listOf("AnimeSalt"),
            ),
            section.streams.associate { requireNotNull(it.sourceName) to it.sameLinkAlsoOn },
        )
    }

    @Test fun meaningfulEpisodeAndQualityQueryValuesRemainDistinct() {
        val sections = listOf(
            AddonStreamGroup("AnimeSalt", "salt", listOf(stream("MyStream", "AnimeSalt", url = "https://cdn.example/ep.m3u8?ep=1&token=one"))),
            AddonStreamGroup("Anidap", "anidap", listOf(stream("Nero", "Anidap", url = "https://cdn.example/ep.m3u8?ep=2&token=two"))),
        ).providerSections()

        assertTrue(sections.all { it.streams.single().sameLinkAlsoOn.isEmpty() })
    }

    @Test fun animeProviderViewOrdersPreferredSourcesEvenWhenTheyHaveNoResults() {
        fun group(name: String, categories: Set<String>, loading: Boolean = false) =
            AddonStreamGroup(name, name, emptyList(), isLoading = loading, sourceCategories = categories)
        val groups = listOf(
            group("Anidap", setOf("anime"), loading = true),
            group("HiAnime", setOf("anime")),
            group("AnimeSalt · Morrow Anime X1", setOf("anime")),
            group("4KHDHub", setOf("movies", "series")),
        )
        val animeGroups = StreamsUiState(groups = groups, selectedFilter = "category:anime").filteredGroups

        assertEquals(
            listOf("AnimeSalt · Morrow Anime X1", "HiAnime", "Anidap"),
            animeGroups.providerSections().sortedForProviderView("category:anime").map { it.addonName },
        )
        assertEquals(
            listOf("4KHDHub", "Anidap", "AnimeSalt · Morrow Anime X1", "HiAnime"),
            groups.providerSections().sortedForProviderView(null).map { it.addonName },
        )
        assertEquals(
            listOf("4KHDHub"),
            StreamsUiState(groups = groups, selectedFilter = "category:movies-series")
                .filteredGroups.providerSections().sortedForProviderView("category:movies-series").map { it.addonName },
        )
    }

    @Test fun completedFilteredSourcesShowEmptyEvenWhenAnotherCategoryIsLoading() {
        val anime = AddonStreamGroup("AnimeSalt", "salt", emptyList(), sourceCategories = setOf("anime"))
        val movie = AddonStreamGroup("MovieBox", "movie", emptyList(), isLoading = true, sourceCategories = setOf("movies"))
        val state = StreamsUiState(groups = listOf(anime, movie), selectedFilter = "category:anime", isAnyLoading = true)

        assertEquals(StreamListStatus.Empty, state.streamListStatus())
        assertEquals(StreamListStatus.Results, state.copy(groups = listOf(anime.copy(isLoading = true), movie)).streamListStatus())
        assertEquals(StreamListStatus.Loading, state.copy(groups = emptyList()).streamListStatus())
        assertEquals(StreamListStatus.Results, state.copy(selectedFilter = null).streamListStatus())
    }
}
