package com.nuvio.app.features.plugins

import com.nuvio.app.features.streams.StreamSessionCache
import co.touchlab.kermit.Logger
import com.nuvio.app.core.network.SupabaseProvider
import com.nuvio.app.features.addons.encodeUnsafeHttpUrlCharacters
import com.nuvio.app.features.addons.httpGetText
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.tmdb.TmdbService
import com.nuvio.app.features.plugins.runtime.PluginRuntime
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.rpc
import kotlinx.atomicfu.atomic
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.put
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.plugins_error_enter_repo_url
import nuvio.composeapp.generated.resources.plugins_error_enter_valid_url
import nuvio.composeapp.generated.resources.plugins_error_provider_not_found
import nuvio.composeapp.generated.resources.plugins_repository_already_installed
import nuvio.composeapp.generated.resources.plugins_repository_install_failed
import nuvio.composeapp.generated.resources.plugins_repository_refresh_failed
import org.jetbrains.compose.resources.getString

@Serializable
private data class PluginRow(
    val url: String,
    val name: String? = null,
    val enabled: Boolean = true,
    @SerialName("sort_order") val sortOrder: Int = 0,
)

@Serializable
private data class PluginPushItem(
    val url: String,
    val name: String = "",
    val enabled: Boolean = true,
    @SerialName("sort_order") val sortOrder: Int = 0,
)

private data class PluginPersistenceSnapshot(
    val profileId: Int,
    val generation: Long,
    val revision: Long,
    val state: PluginsUiState,
)

private data class LoadedPluginState(
    val state: PluginsUiState,
    val requiresMigration: Boolean,
)

private data class ScraperCodeLoadAttempt(
    val scraper: PluginScraper?,
    val failure: String? = null,
)

actual object PluginRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val log = Logger.withTag("PluginRepository")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _uiState = MutableStateFlow(PluginsUiState())
    actual val uiState: StateFlow<PluginsUiState> = _uiState.asStateFlow()

    private var initialized = false
    private var currentProfileId = 1
    private val activeRefreshJobs = mutableMapOf<String, Job>()
    private val persistenceGeneration = atomic(0L)
    private val persistenceRevision = atomic(0L)
    private val persistenceLock = SynchronizedObject()
    private val persistedRevisionByProfile = mutableMapOf<Int, Long>()

    actual fun initialize() {
        val effectiveProfileId = resolveEffectiveProfileId(ProfileRepository.activeProfileId)
        val shouldRefreshStoredRepos = !initialized || currentProfileId != effectiveProfileId
        ensureStateLoadedForProfile(effectiveProfileId)

        val installedUrls = _uiState.value.repositories.map { it.manifestUrl.lowercase() }.toSet()
        if (_uiState.value.scrapers.any { it.repositoryUrl.lowercase() !in installedUrls }) {
            _uiState.update { state ->
                state.copy(scrapers = state.scrapers.filter { it.repositoryUrl.lowercase() in installedUrls })
            }
            persist()
        }

        if (!shouldRefreshStoredRepos) return
        startLiveProviderUpdates()

        val state = _uiState.value
        val nowEpochMs = currentEpochMillis()
        state.repositories.filter { repo ->
            repo.isRefreshing || repo.scraperCount <= 0 || state.scrapers.none { s -> s.repositoryUrl == repo.manifestUrl } || shouldRefreshRepository(repo, state.scrapers, nowEpochMs)
        }.forEach { repo ->
            val hasInstalled = state.scrapers.any { it.repositoryUrl.equals(repo.manifestUrl, ignoreCase = true) }
            if (!hasInstalled) {
                // Nothing installed yet: seed from the built-in snapshot right away.
                refreshRepositoryInternal(repo.manifestUrl, pushAfterRefresh = false, ensureInitialized = false)
            } else {
                // Faster fresh start: providers already work, so let the first stream search have
                // the connection; update in the background once it settles (or after ~25 s).
                scope.launch {
                    val streams = com.nuvio.app.features.streams.StreamsRepository.uiState
                    kotlinx.coroutines.withTimeoutOrNull(25_000L) {
                        // If a search starts in the first few seconds, wait for it to finish.
                        val started = kotlinx.coroutines.withTimeoutOrNull(8_000L) { streams.first { it.isAnyLoading } }
                        if (started != null) streams.first { !it.isAnyLoading }
                    }
                    refreshRepositoryInternal(repo.manifestUrl, pushAfterRefresh = false, ensureInitialized = false)
                }
            }
        }
    }

    private var liveUpdatesJob: kotlinx.coroutines.Job? = null

    /**
     * Light updates without an app update: while Morrow is open, re-check the provider lists every
     * 30 minutes. New providers install and switch on by themselves, changed ones are replaced, and
     * nothing is touched while a stream search is running.
     */
    private fun startLiveProviderUpdates() {
        if (liveUpdatesJob?.isActive == true) return
        liveUpdatesJob = scope.launch {
            while (true) {
                delay(LIVE_PROVIDER_UPDATE_INTERVAL_MS)
                val streams = com.nuvio.app.features.streams.StreamsRepository.uiState
                // Wait (up to 10 min) for a running search to finish first.
                kotlinx.coroutines.withTimeoutOrNull(600_000L) { streams.first { !it.isAnyLoading } }
                _uiState.value.repositories
                    .filterNot { it.isRefreshing }
                    .forEach { repo ->
                        runCatching {
                            refreshRepositoryInternal(repo.manifestUrl, pushAfterRefresh = false, ensureInitialized = false)
                        }
                    }
            }
        }
    }

    actual fun onProfileChanged(profileId: Int) {
        val effectiveProfileId = resolveEffectiveProfileId(profileId)
        if (effectiveProfileId == currentProfileId && initialized) return

        cancelActiveRefreshes()
        StreamSessionCache.clear()
        currentProfileId = effectiveProfileId
        initialized = false
        _uiState.value = PluginsUiState()
    }

    actual fun clearLocalState() {
        cancelActiveRefreshes()
        persistenceGeneration.incrementAndGet()
        currentProfileId = 1
        initialized = false
        _uiState.value = PluginsUiState()
    }

    actual suspend fun pullFromServer(profileId: Int) {
        val effectiveProfileId = resolveEffectiveProfileId(profileId)
        ensureStateLoadedForProfile(effectiveProfileId)
        runCatching {
            val rows = SupabaseProvider.client.postgrest
                .from("plugins")
                .select {
                    filter { eq("profile_id", currentProfileId) }
                    order("sort_order", Order.ASCENDING)
                }
                .decodeList<PluginRow>()

            val urls = MorrowProviderMigration.repositoryUrls(dedupeManifestUrls(rows.map { it.url }))
            val existingState = _uiState.value
            val existingReposByUrl = existingState.repositories.associateBy { it.manifestUrl }
            val nowEpochMs = currentEpochMillis()
            val nextRepos = urls.map { url ->
                val existing = existingReposByUrl[url]
                if (existing == null) {
                    PluginRepositoryItem(
                        manifestUrl = url,
                        name = url.substringBefore("?").substringAfterLast('/'),
                        isRefreshing = true,
                    )
                } else {
                    val shouldRefresh = shouldRefreshRepository(
                        repository = existing,
                        scrapers = existingState.scrapers,
                        nowEpochMs = nowEpochMs,
                    )
                    existing.copy(
                        isRefreshing = shouldRefresh,
                        errorMessage = if (shouldRefresh) null else existing.errorMessage,
                    )
                }
            }
            val nextScrapers = existingState.scrapers.filter { scraper ->
                urls.contains(MorrowProviderMigration.canonical(scraper.repositoryUrl)) &&
                    !MorrowProviderMigration.isRetiredScraper(scraper.repositoryUrl, scraper.id)
            }

            _uiState.value = PluginsUiState(
                pluginsEnabled = _uiState.value.pluginsEnabled,
                groupStreamsByRepository = _uiState.value.groupStreamsByRepository,
                repositories = nextRepos,
                scrapers = nextScrapers,
            )
            persist()

            nextRepos.filter(PluginRepositoryItem::isRefreshing).forEach { repository ->
                refreshRepository(repository.manifestUrl, pushAfterRefresh = false)
            }

            initialized = true
        }.onFailure { error ->
            log.e(error) { "pullFromServer failed" }
        }
    }

    actual suspend fun addRepository(rawUrl: String): AddPluginRepositoryResult {
        initialize()
        val manifestUrl = try {
            normalizeManifestUrl(rawUrl)
        } catch (error: IllegalArgumentException) {
            return AddPluginRepositoryResult.Error(error.message ?: getString(Res.string.plugins_error_enter_valid_url))
        }

        if (_uiState.value.repositories.any { it.manifestUrl == manifestUrl }) {
            return AddPluginRepositoryResult.Error(getString(Res.string.plugins_repository_already_installed))
        }

        return try {
            val previousById = _uiState.value.scrapers.associateBy { it.id }
            val (repo, scrapers) = fetchRepositoryData(
                manifestUrl = manifestUrl,
                previousScrapers = previousById,
            )
            _uiState.update { state ->
                val nextRepos = state.repositories + repo
                val validUrls = nextRepos.map { it.manifestUrl.lowercase() }.toSet()
                state.copy(
                    repositories = nextRepos,
                    scrapers = (state.scrapers.filterNot { it.repositoryUrl.equals(manifestUrl, ignoreCase = true) } + scrapers)
                        .filter { it.repositoryUrl.lowercase() in validUrls },
                )
            }
            persist()
            pushToServer()
            AddPluginRepositoryResult.Success(repo)
        } catch (error: Throwable) {
            AddPluginRepositoryResult.Error(error.message ?: getString(Res.string.plugins_repository_install_failed))
        }
    }

    actual fun removeRepository(manifestUrl: String) {
        initialize()
        _uiState.update { state ->
            val remainingRepos = state.repositories.filterNot { it.manifestUrl == manifestUrl }
            val remainingUrls = remainingRepos.map { it.manifestUrl.lowercase() }.toSet()
            state.copy(
                repositories = remainingRepos,
                scrapers = state.scrapers.filter { it.repositoryUrl.lowercase() in remainingUrls },
            )
        }
        persist()
        pushToServer()
    }

    actual fun refreshAll() {
        initialize()
        _uiState.value.repositories.forEach { repo ->
            refreshRepositoryInternal(repo.manifestUrl, pushAfterRefresh = false, ensureInitialized = false)
        }
    }

    actual fun refreshRepository(manifestUrl: String, pushAfterRefresh: Boolean) {
        refreshRepositoryInternal(manifestUrl, pushAfterRefresh, ensureInitialized = true)
    }

    private fun refreshRepositoryInternal(
        manifestUrl: String,
        pushAfterRefresh: Boolean,
        ensureInitialized: Boolean,
    ) {
        if (ensureInitialized) {
            initialize()
        }
        val existingJob = activeRefreshJobs[manifestUrl]
        if (existingJob?.isActive == true) return

        markRefreshing(manifestUrl)
        var refreshJob: Job? = null
        refreshJob = scope.launch {
            try {
                // Fresh install: show the bundled providers instantly, then update from GitHub.
                val hasInstalledScrapers = _uiState.value.scrapers.any {
                    it.repositoryUrl.equals(manifestUrl, ignoreCase = true)
                }
                if (!hasInstalledScrapers && BundledProviderSnapshot.hasSnapshot(manifestUrl)) {
                    runCatching {
                        fetchRepositoryData(manifestUrl, emptyMap(), fromBundledSnapshot = true)
                    }.onSuccess { (repo, scrapers) ->
                        if (scrapers.isNotEmpty()) {
                            _uiState.update { state ->
                                if (state.repositories.none { it.manifestUrl == manifestUrl }) return@update state
                                if (state.scrapers.any { it.repositoryUrl.equals(manifestUrl, ignoreCase = true) }) return@update state
                                StreamSessionCache.clear()
                                state.copy(
                                    repositories = state.repositories.map { existing ->
                                        if (existing.manifestUrl == manifestUrl) repo.copy(isRefreshing = true) else existing
                                    },
                                    scrapers = state.scrapers + scrapers,
                                )
                            }
                            persist()
                        }
                    }.onFailure { error ->
                        log.w(error) { "Bundled provider snapshot unavailable for $manifestUrl" }
                    }
                }
                val result = runCatching {
                    val previous = _uiState.value.scrapers.associateBy { it.id }
                    fetchRepositoryData(manifestUrl, previous)
                }

                _uiState.update { state ->
                    if (state.repositories.none { it.manifestUrl == manifestUrl }) return@update state
                    result.fold(
                        onSuccess = { (repo, scrapers) ->
                            // Only drop cached stream results when some provider's code actually changed.
                            val oldVersions = state.scrapers
                                .filter { it.repositoryUrl.equals(manifestUrl, ignoreCase = true) }
                                .associate { it.id to it.version }
                            if (scrapers.any { oldVersions[it.id] != it.version } || oldVersions.size != scrapers.size) {
                                StreamSessionCache.clear()
                            }
                            val updatedRepos = state.repositories.map { existing ->
                                if (existing.manifestUrl == manifestUrl) repo else existing
                            }
                            val validUrls = updatedRepos.map { it.manifestUrl.lowercase() }.toSet()
                            state.copy(
                                repositories = updatedRepos,
                                scrapers = (state.scrapers.filterNot { it.repositoryUrl.equals(manifestUrl, ignoreCase = true) } + scrapers)
                                    .filter { it.repositoryUrl.lowercase() in validUrls },
                            )
                        },
                        onFailure = { error ->
                            state.copy(
                                repositories = state.repositories.map { existing ->
                                    if (existing.manifestUrl == manifestUrl) {
                                        existing.copy(
                                            isRefreshing = false,
                                            errorMessage = error.message ?: runBlocking { getString(Res.string.plugins_repository_refresh_failed) },
                                        )
                                    } else {
                                        existing
                                    }
                                },
                            )
                        },
                    )
                }
                persist()
                if (pushAfterRefresh) {
                    pushToServer()
                }
            } finally {
                if (activeRefreshJobs[manifestUrl] === refreshJob) {
                    activeRefreshJobs.remove(manifestUrl)
                }
            }
        }
        activeRefreshJobs[manifestUrl] = refreshJob
    }

    actual fun toggleScraper(scraperId: String, enabled: Boolean) {
        initialize()
        _uiState.update { state ->
            state.copy(
                scrapers = state.scrapers.map { scraper ->
                    if (scraper.id == scraperId) {
                        scraper.copy(enabled = if (scraper.manifestEnabled) enabled else false)
                    } else {
                        scraper
                    }
                },
            )
        }
        persist()
    }

    actual fun setPluginsEnabled(enabled: Boolean) {
        initialize()
        _uiState.update { it.copy(pluginsEnabled = enabled) }
        persist()
    }

    actual fun setGroupStreamsByRepository(enabled: Boolean) {
        initialize()
        _uiState.update { it.copy(groupStreamsByRepository = enabled) }
        persist()
    }

    actual fun setLocalPluginSearchPaused(paused: Boolean) {
        PluginRuntime.setSearchPaused(paused)
    }

    actual fun getEnabledScrapersForType(type: String): List<PluginScraper> {
        initialize()
        if (!_uiState.value.pluginsEnabled) return emptyList()
        val installedUrls = _uiState.value.repositories.map { it.manifestUrl.lowercase() }.toSet()
        return _uiState.value.scrapers.filter { scraper ->
            scraper.enabled &&
                scraper.supportsType(type) &&
                scraper.repositoryUrl.lowercase() in installedUrls &&
                !MorrowProviderMigration.isRetiredScraper(scraper.repositoryUrl, scraper.id)
        }
    }

    actual fun getEnabledScrapersForAnime(isSeries: Boolean): List<PluginScraper> =
        mergeAnimeRouteScrapers(
            animeScrapers = getEnabledScrapersForType("anime"),
            conventionalScrapers = getEnabledScrapersForType(if (isSeries) "tv" else "movie"),
            isSeries = isSeries,
        )

    actual suspend fun testScraper(scraperId: String): Result<List<PluginRuntimeResult>> {
        initialize()
        val scraper = _uiState.value.scrapers.find { it.id == scraperId }
            ?: return Result.failure(IllegalArgumentException(getString(Res.string.plugins_error_provider_not_found)))

        val mediaType = if (scraper.supportsType("movie")) "movie" else "tv"
        val season = if (mediaType == "tv") 1 else null
        val episode = if (mediaType == "tv") 1 else null
        return executeScraperInternal(
            scraper = scraper,
            tmdbId = "603",
            mediaType = mediaType,
            season = season,
            episode = episode,
            respectSearchPause = false,
        )
    }

    actual suspend fun executeScraper(
        scraper: PluginScraper,
        tmdbId: String,
        mediaType: String,
        season: Int?,
        episode: Int?,
        animeEpisodeNumber: Int?,
        animeTitle: String?,
        animeSeasonEpisodeNumber: Int?,
        animeMalId: Int?,
        animeEpisodeMalId: Int?,
        animeEntryEpisodeNumber: Int?,
        animeTitleAliases: List<String>,
        knownMediaLookupId: String?,
    ): Result<List<PluginRuntimeResult>> = executeScraperInternal(
        scraper = scraper,
        tmdbId = tmdbId,
        mediaType = mediaType,
        season = season,
        episode = episode,
        animeEpisodeNumber = animeEpisodeNumber,
        animeTitle = animeTitle,
        animeSeasonEpisodeNumber = animeSeasonEpisodeNumber,
        animeMalId = animeMalId,
        animeEpisodeMalId = animeEpisodeMalId,
        animeEntryEpisodeNumber = animeEntryEpisodeNumber,
        animeTitleAliases = animeTitleAliases,
        knownMediaLookupId = knownMediaLookupId,
        respectSearchPause = true,
    )

    private suspend fun executeScraperInternal(
        scraper: PluginScraper,
        tmdbId: String,
        mediaType: String,
        season: Int?,
        episode: Int?,
        animeEpisodeNumber: Int? = null,
        animeTitle: String? = null,
        animeSeasonEpisodeNumber: Int? = null,
        animeMalId: Int? = null,
        animeEpisodeMalId: Int? = null,
        animeEntryEpisodeNumber: Int? = null,
        animeTitleAliases: List<String> = emptyList(),
        knownMediaLookupId: String? = null,
        respectSearchPause: Boolean,
    ): Result<List<PluginRuntimeResult>> {
        val effectiveMediaType = if (mediaType.equals("anime", ignoreCase = true)) {
            if (season != null || episode != null) "tv" else "movie"
        } else {
            normalizePluginType(mediaType)
        }

        val animeNumbering = scraper.animeEpisodeNumberingMode()
        if (mediaType.equals("anime", ignoreCase = true) &&
            animeNumbering == "absolute" &&
            (season ?: 1) > 1 &&
            animeEpisodeNumber == null && animeEntryEpisodeNumber == null
        ) {
            return Result.failure(IllegalStateException(
                "This provider uses a flat episode catalog, but Morrow could not map this season to an absolute episode number."
            ))
        }

        val animeMapping = if (Regex("^(anilist|mal|kitsu):", RegexOption.IGNORE_CASE).containsMatchIn(tmdbId)) {
            com.nuvio.app.features.anime.AnimeMetadataService.getMappingsForLookupId(tmdbId)
        } else null
        val callContext = buildMap<String, String> {
            put("originalId", tmdbId)
            buildPluginAnimeCallContext(
                isAnimeRequest = isAnimePluginRequest(
                    mediaType = mediaType,
                    animeEpisodeNumber = animeEpisodeNumber,
                    animeTitle = animeTitle,
                    animeSeasonEpisodeNumber = animeSeasonEpisodeNumber,
                    animeMalId = animeMalId,
                    animeEpisodeMalId = animeEpisodeMalId,
                ),
                numbering = if (animeEntryEpisodeNumber != null) "anilist-entry" else animeNumbering,
                season = season,
                episode = animeSeasonEpisodeNumber ?: episode,
                absoluteEpisode = animeEpisodeNumber,
                title = animeTitle,
                seriesMalId = animeMalId ?: animeMapping?.mappings?.mal_id,
                episodeMalId = animeEpisodeMalId,
                mappedAniListId = Regex("(?i)^anilist:(\\d+)$").matchEntire(tmdbId)?.groupValues?.get(1)?.toIntOrNull()
                    ?: animeMapping?.mappings?.anilist_id,
                mappedEnglishTitle = animeMapping?.titles?.get("en"),
                entryEpisode = animeEntryEpisodeNumber,
                titleAliases = animeTitleAliases,
            ).forEach { (key, value) -> put(key, value) }
        }

        val resolvedTmdbId = resolvePluginTmdbId(
            tmdbId = tmdbId,
            mediaType = effectiveMediaType,
            knownMediaLookupId = knownMediaLookupId,
        )

        return runCatching {
            PluginRuntime.executePlugin(
                code = scraper.code,
                tmdbId = resolvedTmdbId,
                mediaType = effectiveMediaType,
                season = season,
                episode = episode,
                scraperId = scraper.id,
                respectSearchPause = respectSearchPause,
                callContext = callContext,
            )
        }
    }

    private suspend fun resolvePluginTmdbId(
        tmdbId: String,
        mediaType: String,
        knownMediaLookupId: String? = null,
    ): String {
        val trimmed = tmdbId.trim()
        if (trimmed.isBlank()) return tmdbId

        // Anime providers are called with an AniList id that is mapped to TMDB online (AniZip).
        // When that mapping was slow or failed, providers that need a TMDB id got "anilist:..."
        // and answered nothing until a later refresh. The title's own TMDB/IMDb id covers that.
        val resolved = TmdbService.ensureTmdbId(
            videoId = trimmed,
            mediaType = mediaType,
        ) ?: knownMediaLookupId?.trim()?.takeIf { it.isNotBlank() && !it.equals(trimmed, ignoreCase = true) }
            ?.let { TmdbService.ensureTmdbId(videoId = it, mediaType = mediaType) }
        ?: trimmed
        if (resolved != trimmed) {
            log.d { "Resolved plugin tmdbId '$trimmed' ($mediaType) -> '$resolved'" }
        }
        return resolved
    }

    private suspend fun fetchRepositoryData(
        manifestUrl: String,
        previousScrapers: Map<String, PluginScraper>,
        fromBundledSnapshot: Boolean = false,
    ): Pair<PluginRepositoryItem, List<PluginScraper>> {
        val storageProfileId = currentProfileId
        suspend fun loadText(url: String, timeoutMillis: Long): String =
            if (fromBundledSnapshot) {
                BundledProviderSnapshot.text(url) ?: error("Not in bundled snapshot")
            } else {
                bundledPluginPreviewText(url) ?: httpGetText(url, timeoutMillis = timeoutMillis)
            }
        return withContext(Dispatchers.Default) {
            // A slow line (raw.githubusercontent can take 5+ s) shouldn't fail the whole update:
            // retry the manifest before giving up.
            var payload: String? = null
            var manifestError: Exception? = null
            for (attempt in 0 until if (fromBundledSnapshot) 1 else 3) {
                try {
                    payload = loadText(manifestUrl, 25_000L)
                    break
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    manifestError = error
                    delay(2_000L * (attempt + 1))
                }
            }
            payload ?: throw (manifestError ?: IllegalStateException("manifest download failed"))
            val manifest = PluginManifestParser.parse(payload)
            val baseUrl = manifestUrl.substringBefore("?").removeSuffix("/manifest.json")

            val downloadSemaphore = Semaphore(if (fromBundledSnapshot) 16 else 6)
            val supportedManifestScrapers = manifest.scrapers.filter { scraper ->
                // Manifest-disabled entries can never be enabled, so don't download them.
                scraper.enabled &&
                scraper.isSupportedOnCurrentPlatform() &&
                    !MorrowProviderMigration.isRetiredScraper(manifestUrl, scraper.id)
            }
            val attempts = coroutineScope {
                supportedManifestScrapers.map { info ->
                    async {
                        downloadSemaphore.withPermit {
                            val scraperId = "${manifestUrl.lowercase()}:${info.id}"
                            val previous = previousScrapers[scraperId]
                            val codeUrl = if (info.filename.startsWith("http://") || info.filename.startsWith("https://")) {
                                info.filename
                            } else {
                                val clean = info.filename.trimStart('/')
                                if (baseUrl.endsWith("/providers") && clean.startsWith("providers/")) {
                                    "$baseUrl/${clean.removePrefix("providers/")}"
                                } else {
                                    "$baseUrl/$clean"
                                }
                            }
                            try {
                                // Unchanged version: keep the installed code, no download.
                                val reusable = !fromBundledSnapshot && previous != null &&
                                    previous.version == info.version &&
                                    previous.filename == info.filename &&
                                    previous.code.isNotBlank()
                                val code = if (reusable) {
                                    previous!!.code
                                } else {
                                    // raw.githubusercontent.com can be slow on some networks:
                                    // generous timeout plus retries instead of falling back to stale code.
                                    var lastError: Exception? = null
                                    var downloaded: String? = null
                                    for (attempt in 0 until 3) {
                                        try {
                                            downloaded = loadText(codeUrl, 30_000L)
                                            break
                                        } catch (error: CancellationException) {
                                            throw error
                                        } catch (error: Exception) {
                                            lastError = error
                                            if (fromBundledSnapshot) break
                                            delay(1_000L * (attempt + 1))
                                        }
                                    }
                                    downloaded ?: throw (lastError ?: IllegalStateException("download failed"))
                                }
                                require(code.isNotBlank()) { "Provider script is empty" }
                                if (!reusable) {
                                    val cached = PluginStorage.saveScraperCode(
                                        profileId = storageProfileId,
                                        scraperId = scraperId,
                                        code = code,
                                        overwrite = true,
                                    )
                                    if (!cached) {
                                        log.w { "Failed to cache plugin scraper $scraperId" }
                                    }
                                }
                                val enabled = when {
                                    !info.enabled -> false
                                    previous?.manifestEnabled == false -> true
                                    previous != null -> previous.enabled
                                    else -> info.enabled
                                }

                                ScraperCodeLoadAttempt(
                                    scraper = PluginScraper(
                                        id = scraperId,
                                        repositoryUrl = manifestUrl,
                                        name = cleanProviderDisplayName(info.name),
                                        description = info.description.orEmpty(),
                                        version = info.version,
                                        filename = info.filename,
                                        supportedTypes = info.supportedTypes,
                                        enabled = enabled,
                                        manifestEnabled = info.enabled,
                                        hasSettings = info.hasSettings,
                                        logo = info.logo,
                                        contentLanguage = info.contentLanguage ?: emptyList(),
                                        formats = info.formats ?: info.supportedFormats,
                                        animeEpisodeNumbering = info.animeEpisodeNumbering,
                                        tags = info.tags.orEmpty(),
                                        code = code,
                                    ),
                                )
                            } catch (error: CancellationException) {
                                throw error
                            } catch (error: Exception) {
                                val cached = previous?.retainCachedCodeAfterLoadFailure(
                                    scraperId = scraperId,
                                    repositoryUrl = manifestUrl,
                                    manifestScraper = info,
                                )
                                val reason = error.message?.replace(Regex("\\s+"), " ")
                                    ?.take(160)
                                    ?.ifBlank { null }
                                    ?: "download failed"
                                val detail = buildString {
                                    append(info.name).append(": ").append(reason)
                                    if (cached != null) append(" (using cached v").append(cached.version).append(')')
                                    else append(" (provider not installed)")
                                }
                                log.w(error) { "Failed to load provider scraper $scraperId; cached=${cached != null}" }
                                ScraperCodeLoadAttempt(scraper = cached, failure = detail)
                            }
                        }
                    }
                }.awaitAll()
            }
            val scrapers = attempts.mapNotNull { it.scraper }
            val failures = attempts.mapNotNull { it.failure }

            val repo = PluginRepositoryItem(
                manifestUrl = manifestUrl,
                name = manifest.name,
                description = manifest.description,
                version = manifest.version,
                // The badge reports the manifest roster; missing scripts are called out below instead of silently changing the count.
                scraperCount = supportedManifestScrapers.size,
                lastUpdated = currentEpochMillis(),
                isRefreshing = false,
                errorMessage = failures.takeIf { it.isNotEmpty() }?.joinToString(
                    prefix = "Updated ${attempts.count { it.failure == null }} of ${supportedManifestScrapers.size} providers (older copies kept for the rest): ",
                    separator = "; ",
                ),
            )
            repo to scrapers
        }
    }

    private fun PluginManifestScraper.isSupportedOnCurrentPlatform(): Boolean {
        val platformTags = currentPluginPlatformTags().map { it.lowercase() }.toSet()
        val supported = supportedPlatforms?.map { it.lowercase() }?.toSet().orEmpty()
        val disabled = disabledPlatforms?.map { it.lowercase() }?.toSet().orEmpty()
        if (platformTags.any { it in disabled }) return false
        if (supported.isNotEmpty() && platformTags.none { it in supported }) {
            if (platformTags.contains("desktop") || platformTags.contains("windows") || platformTags.contains("jvm")) {
                return true
            }
            return false
        }
        return true
    }

    private fun shouldRefreshRepository(
        repository: PluginRepositoryItem,
        scrapers: List<PluginScraper>,
        nowEpochMs: Long,
    ): Boolean {
        val bundledManifest = bundledPluginPreviewText(repository.manifestUrl)
        val bundledVersion = bundledManifest?.let { payload ->
            runCatching { PluginManifestParser.parse(payload).version }.getOrNull()
        }
        val installedScraperCount = scrapers.count { scraper ->
            scraper.repositoryUrl.equals(repository.manifestUrl, ignoreCase = true)
        }
        val missingScraperCode = installedScraperCount < repository.scraperCount
        return when {
            repository.scraperCount <= 0 || missingScraperCode -> true
            // Built-in providers still update from GitHub: the bundle only covers the first launch.
            bundledManifest != null -> isBundledPluginRepositoryRefreshDue(repository.version, bundledVersion) ||
                isPluginRepositoryRefreshDue(repository.lastUpdated, nowEpochMs)
            else -> isPluginRepositoryRefreshDue(repository.lastUpdated, nowEpochMs)
        }
    }

    private fun markRefreshing(manifestUrl: String) {
        _uiState.update { state ->
            state.copy(
                repositories = state.repositories.map { repo ->
                    if (repo.manifestUrl == manifestUrl) {
                        repo.copy(isRefreshing = true, errorMessage = null)
                    } else {
                        repo
                    }
                },
            )
        }
    }

    private fun pushToServer() {
        scope.launch {
            runCatching {
                val repos = _uiState.value.repositories.mapIndexed { index, repo ->
                    PluginPushItem(
                        url = repo.manifestUrl,
                        name = repo.name,
                        enabled = true,
                        sortOrder = index,
                    )
                }

                val params = buildJsonObject {
                    put("p_profile_id", currentProfileId)
                    put("p_plugins", json.encodeToJsonElement(repos))
                }
                SupabaseProvider.client.postgrest.rpc("sync_push_plugins", params)
            }.onFailure { error ->
                log.e(error) { "pushToServer failed" }
            }
        }
    }

    private fun persist() {
        val snapshot = PluginPersistenceSnapshot(
            profileId = currentProfileId,
            generation = persistenceGeneration.value,
            revision = persistenceRevision.incrementAndGet(),
            state = _uiState.value,
        )
        val requiresCodeWrite = snapshot.state.scrapers.any { scraper ->
            !PluginStorage.hasScraperCode(snapshot.profileId, scraper.id)
        }
        if (requiresCodeWrite) {
            scope.launch { persist(snapshot) }
        } else {
            persist(snapshot)
        }
    }

    private fun persist(snapshot: PluginPersistenceSnapshot) {
        if (snapshot.generation != persistenceGeneration.value) return
        var cached = true
        snapshot.state.scrapers.forEach { scraper ->
            val scraperCached = PluginStorage.saveScraperCode(
                profileId = snapshot.profileId,
                scraperId = scraper.id,
                code = scraper.code,
                overwrite = false,
            )
            cached = scraperCached && cached
        }
        if (!cached || snapshot.generation != persistenceGeneration.value) {
            if (!cached) {
                log.w { "Failed to persist plugin scraper cache for profile ${snapshot.profileId}" }
            }
            return
        }

        synchronized(persistenceLock) {
            if (snapshot.generation != persistenceGeneration.value) return@synchronized
            val persistedRevision = persistedRevisionByProfile[snapshot.profileId] ?: Long.MIN_VALUE
            if (snapshot.revision < persistedRevision) return@synchronized
            val payload = snapshot.state.toStoredPluginsState()
            PluginStorage.saveState(snapshot.profileId, json.encodeToString(payload))
            persistedRevisionByProfile[snapshot.profileId] = snapshot.revision
        }
    }

    private fun loadStoredState(profileId: Int): StoredPluginsState? {
        val raw = PluginStorage.loadState(profileId)?.trim().orEmpty()
        if (raw.isBlank()) return null
        return runCatching {
            json.decodeFromString<StoredPluginsState>(raw)
        }.getOrNull()
    }

    private fun cancelActiveRefreshes() {
        activeRefreshJobs.values.forEach(Job::cancel)
        activeRefreshJobs.clear()
    }

    private fun ensureStateLoadedForProfile(profileId: Int) {
        if (initialized && currentProfileId == profileId) return

        if (currentProfileId != profileId) {
            cancelActiveRefreshes()
        }

        currentProfileId = profileId
        val loadedState = loadStateAsUiState(profileId)
        _uiState.value = loadedState.state
        initialized = true
        if (loadedState.requiresMigration) persist()
        loadedState.state.repositories
            .filter { it.isRefreshing || it.scraperCount <= 0 }
            .forEach { repo ->
                scope.launch {
                    refreshRepository(repo.manifestUrl, pushAfterRefresh = false)
                }
            }
    }

    private fun loadStateAsUiState(profileId: Int): LoadedPluginState {
        val stored = loadStoredState(profileId)
        var requiresMigration = false
        val rawScrapers = stored?.scrapers
            ?.mapNotNull { storedScraper ->
                storedScraper.restorePluginScraper { scraperId ->
                    PluginStorage.loadScraperCode(profileId, scraperId)
                }?.also { restored ->
                    requiresMigration = requiresMigration || restored.requiresMigration
                }?.scraper
            }
            ?: emptyList()
        if (rawScrapers.any { MorrowProviderMigration.isRetiredScraper(it.repositoryUrl, it.id) ||
            MorrowProviderMigration.canonical(it.repositoryUrl) != it.repositoryUrl }) {
            requiresMigration = true
        }
        val scrapers = rawScrapers.filterNot { MorrowProviderMigration.isRetiredScraper(it.repositoryUrl, it.id) }
            .map { scraper ->
                val url = MorrowProviderMigration.canonical(scraper.repositoryUrl)
                if (url == scraper.repositoryUrl) scraper else
                    scraper.copy(repositoryUrl = url, id = "$url:${scraper.id.substringAfterLast(':')}")
            }.distinctBy { it.id }
        val defaultPluginRepoUrls = MorrowProviderMigration.defaults
        val storedRepos = stored?.repositories?.filterNot { MorrowProviderMigration.isLegacy(it.manifestUrl) }
            ?.map { it.copy(manifestUrl = MorrowProviderMigration.canonical(it.manifestUrl)) }
            ?.distinctBy { it.manifestUrl }
        if (stored?.repositories?.any { MorrowProviderMigration.isLegacy(it.manifestUrl) ||
            MorrowProviderMigration.canonical(it.manifestUrl) != it.manifestUrl } == true) {
            requiresMigration = true
        }
        val existingUrls = storedRepos?.map { it.manifestUrl }?.toSet().orEmpty()
        val missingDefaults = defaultPluginRepoUrls.filterNot { it in existingUrls }.map { url ->
            requiresMigration = true
            PluginRepositoryItem(
                manifestUrl = url,
                name = when {
                    url.contains("morrowx1movies") -> "Morrow Movies & TV"
                    url.contains("morrowx1anime") -> "Morrow Anime X1"
                    url.contains("morrowx2anime") -> "Morrow Anime 2 - Regional & Dub"
                    else -> url.substringBefore("?").substringAfterLast('/')
                },
                description = "Pre-installed native provider scrapers",
                version = "1.2.0",
                isRefreshing = true,
            )
        }

        val nowEpochMs = currentEpochMillis()
        val repositories = if (storedRepos.isNullOrEmpty()) {
            requiresMigration = true
            missingDefaults
        } else {
            storedRepos.map { storedRepo ->
                val hasScrapers = scrapers.any { scraper ->
                    scraper.repositoryUrl.equals(storedRepo.manifestUrl, ignoreCase = true)
                }
                val repository = PluginRepositoryItem(
                    manifestUrl = storedRepo.manifestUrl,
                    name = when {
                        storedRepo.manifestUrl.contains("morrowx1movies") -> "Morrow Movies & TV"
                        storedRepo.manifestUrl.contains("morrowx1anime") -> "Morrow Anime X1"
                        storedRepo.manifestUrl.contains("morrowx2anime") -> "Morrow Anime 2 - Regional & Dub"
                        else -> storedRepo.name
                    },
                    description = storedRepo.description,
                    version = storedRepo.version,
                    scraperCount = storedRepo.scraperCount,
                    lastUpdated = storedRepo.lastUpdated,
                    errorMessage = null,
                )
                repository.copy(
                    isRefreshing = !hasScrapers || shouldRefreshRepository(repository, scrapers, nowEpochMs),
                )
            } + missingDefaults
        }

        val validRepoUrls = repositories.map { it.manifestUrl.lowercase() }.toSet()
        val finalScrapers = scrapers.filter { it.repositoryUrl.lowercase() in validRepoUrls }
        if (finalScrapers.size != scrapers.size) {
            requiresMigration = true
        }

        return LoadedPluginState(
            state = PluginsUiState(
                pluginsEnabled = stored?.pluginsEnabled ?: true,
                groupStreamsByRepository = stored?.groupStreamsByRepository ?: false,
                repositories = repositories,
                scrapers = finalScrapers,
            ),
            requiresMigration = requiresMigration,
        )
    }

    private fun dedupeManifestUrls(urls: List<String>): List<String> =
        urls.map(::ensureManifestSuffix).distinct()

    private fun ensureManifestSuffix(url: String): String {
        val path = url.substringBefore("?").trimEnd('/')
        val query = url.substringAfter("?", "")
        val withSuffix = if (path.endsWith("/manifest.json")) path else "$path/manifest.json"
        val manifestUrl = if (query.isEmpty()) withSuffix else "$withSuffix?$query"
        return manifestUrl.encodeUnsafeHttpUrlCharacters()
    }

    private fun normalizeManifestUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        require(trimmed.isNotEmpty()) { runBlocking { getString(Res.string.plugins_error_enter_repo_url) } }

        val normalizedScheme = when {
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            else -> "https://$trimmed"
        }

        val withoutFragment = normalizedScheme.substringBefore("#")
        val query = withoutFragment.substringAfter("?", "")
        val path = withoutFragment.substringBefore("?").trimEnd('/')
        val manifestPath = if (path.endsWith("/manifest.json")) path else "$path/manifest.json"
        val manifestUrl = if (query.isEmpty()) manifestPath else "$manifestPath?$query"
        return manifestUrl.encodeUnsafeHttpUrlCharacters()
    }

    private fun resolveEffectiveProfileId(profileId: Int): Int {
        val active = ProfileRepository.state.value.activeProfile
        return if (active != null && !active.id.isBlank() && active.usesPrimaryPlugins) 1 else profileId
    }
}

private const val LIVE_PROVIDER_UPDATE_INTERVAL_MS = 30L * 60L * 1000L
