package com.nuvio.app.features.home

import co.touchlab.kermit.Logger
import com.nuvio.app.features.addons.ManagedAddon
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.enabledAddons
import com.nuvio.app.features.catalog.CatalogTarget
import com.nuvio.app.features.catalog.CatalogPage
import com.nuvio.app.features.catalog.fetchCatalogPage
import com.nuvio.app.features.catalog.mergeCatalogItems
import com.nuvio.app.features.collection.Collection
import com.nuvio.app.features.collection.CollectionRepository
import com.nuvio.app.features.collection.CollectionSource
import com.nuvio.app.features.collection.TmdbCollectionSourceResolver
import com.nuvio.app.features.collection.catalogRouteKey
import com.nuvio.app.features.collection.findCollectionCatalog
import com.nuvio.app.features.trakt.TraktPublicListSourceResolver
import com.nuvio.app.features.watchprogress.CurrentDateProvider
import com.nuvio.app.isDesktop
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.atomicfu.atomic
import kotlin.math.absoluteValue
import kotlin.random.Random
import kotlin.time.TimeSource

object HomeRepository {
    private val log = Logger.withTag("HomeRepository")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var activeJob: Job? = null
    private val refreshSequence = atomic(0L)
    private var requestedRefreshSignature: String? = null
    private var currentAddonSignature: String? = null
    private var activeRequestKey: String? = null
    private var currentRequestKey: String? = null
    private var currentDefinitions: List<HomeCatalogDefinition> = emptyList()
    private var cachedSections: Map<String, HomeCatalogSection> = emptyMap()
    private val sectionLoadedAt = mutableMapOf<String, TimeSource.Monotonic.ValueTimeMark>()
    private var cachedCollectionHeroItems: List<MetaPreview> = emptyList()
    private var collectionHeroJob: Job? = null
    private var collectionHeroRequestKey: String? = null
    private var lastPublishedCatalogHeroEmpty: Boolean = true
    private var lastErrorMessage: String? = null

    fun refresh(
        addons: List<ManagedAddon>,
        force: Boolean = false,
        definitions: List<HomeCatalogDefinition>? = null,
    ) {
        val activeAddons = addons.enabledAddons()
        val addonSignature = activeAddons.joinToString("|") { addon ->
            val manifest = addon.manifest
            listOf(
                addon.manifestUrl,
                manifest?.id.orEmpty(),
                manifest?.version.orEmpty(),
                addon.userSetName.orEmpty(),
                manifest?.catalogs.orEmpty().joinToString(",") { "${it.type}:${it.id}:${it.name}" },
            ).joinToString("\u001f")
        }
        val suppliedRefreshSignature = definitions?.joinToString(
            separator = "|",
            transform = HomeCatalogDefinition::cacheKey,
        )
        if (
            !force &&
            suppliedRefreshSignature != null &&
            activeJob?.isActive == true &&
            requestedRefreshSignature == suppliedRefreshSignature
        ) return
        if (suppliedRefreshSignature != null) requestedRefreshSignature = suppliedRefreshSignature
        // Netflix-style personal rows build in the background, independent of addons.
        PersonalizedHomeRepository.refresh(
            nowMs = com.nuvio.app.features.watchprogress.WatchProgressClock.nowEpochMs(),
            force = force,
        )
        val sequence = refreshSequence.incrementAndGet()
        activeJob?.cancel()
        activeRequestKey = null
        currentRequestKey = null
        val reusableDefinitions = definitions ?: currentDefinitions.takeIf {
            currentAddonSignature == addonSignature
        }
        if (reusableDefinitions != null && currentAddonSignature == addonSignature) {
            currentDefinitions = reusableDefinitions
            val keys = reusableDefinitions.mapTo(mutableSetOf(), HomeCatalogDefinition::cacheKey)
            cachedSections = cachedSections.filterKeys(keys::contains)
            val requestKey = reusableDefinitions.joinToString("|", transform = HomeCatalogDefinition::cacheKey)
            currentRequestKey = requestKey
            activeRequestKey = requestKey
            publishCurrentState(isLoading = true, requestKey = requestKey)
        } else {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        }
        activeJob = scope.launch {
            // Catalog definitions include localized labels. Build them off the UI
            // dispatcher so large addon collections cannot hitch profile selection
            // or the first Home frame.
            val requests = reusableDefinitions ?: buildHomeCatalogDefinitions(activeAddons)
            if (refreshSequence.value != sequence) return@launch
            val requestSignature = requests.joinToString(
                separator = "|",
                transform = HomeCatalogDefinition::cacheKey,
            )

            currentDefinitions = requests
            currentAddonSignature = addonSignature
            val requestCacheKeys = requests.mapTo(mutableSetOf(), HomeCatalogDefinition::cacheKey)
            cachedSections = cachedSections.filterKeys(requestCacheKeys::contains)
            val requestKey = requestSignature
            currentRequestKey = requestKey

            if (requests.isEmpty()) {
                activeRequestKey = null
                cachedSections = emptyMap()
                lastErrorMessage = null
                publishCurrentState(
                    isLoading = false,
                    requestKey = requestKey,
                )
                ensureCollectionHeroFallback(
                    addons = activeAddons,
                    forceRefresh = force,
                    refreshSources = true,
                    requestKey = requestKey,
                )
                return@launch
            }

            activeRequestKey = requestKey
            // Repaint compatible in-memory sections immediately while refreshed
            // catalog requests run. This keeps a same-profile Home refresh useful
            // while remote catalogs are being revalidated.
            publishCurrentState(
                isLoading = true,
                requestKey = requestKey,
            )

            val refreshStartedAt = TimeSource.Monotonic.markNow()
            var firstCatalogResponseLogged = false
            // Rows fetched moments ago (e.g. before another addon manifest arrived) are
            // reused instead of refetched, so first launch only loads the new rows.
            val nowMark = TimeSource.Monotonic.markNow()
            val prioritizedRequests = prioritizeDefinitions(
                definitions = requests,
                snapshot = HomeCatalogSettingsRepository.snapshot(),
            ).filter { request ->
                force || cachedSections[request.cacheKey] == null ||
                    sectionLoadedAt[request.cacheKey]?.let { (nowMark - it) > RECENT_SECTION_REUSE } != false
            }
            val loadedSections = linkedMapOf<String, HomeCatalogSection>().apply {
                putAll(cachedSections)
            }
            var firstErrorMessage: String? = null
            forEachHomeCatalogResult(
                requests = prioritizedRequests,
                maxConcurrent = if (isDesktop) {
                    DESKTOP_HOME_CATALOG_FETCH_CONCURRENCY
                } else {
                    HOME_CATALOG_FETCH_BATCH_SIZE
                },
                fetch = { request -> request.toSection(forceRefresh = force) },
            ) { request, result ->
                if (refreshSequence.value != sequence || activeRequestKey != requestKey) {
                    return@forEachHomeCatalogResult
                }
                result.getOrNull()?.let { section ->
                    loadedSections[request.cacheKey] = section
                    sectionLoadedAt[request.cacheKey] = TimeSource.Monotonic.markNow()
                }
                if (firstErrorMessage == null) {
                    firstErrorMessage = result.exceptionOrNull()?.message
                }
                if (result.isSuccess && !firstCatalogResponseLogged) {
                    firstCatalogResponseLogged = true
                    log.i {
                        "First home catalog response for ${request.addonName}/${request.catalogId} " +
                            "arrived in ${refreshStartedAt.elapsedNow()}"
                    }
                }
                cachedSections = loadedSections.toMap()
                lastErrorMessage = firstErrorMessage
                if (result.isSuccess) {
                    publishCurrentState(
                        isLoading = true,
                        requestKey = requestKey,
                    )
                }
            }

            if (refreshSequence.value != sequence || activeRequestKey != requestKey) return@launch

            cachedSections = loadedSections.toMap()
            lastErrorMessage = firstErrorMessage
            activeRequestKey = null
            publishCurrentState(
                isLoading = false,
                requestKey = requestKey,
            )
            log.i {
                "Home catalog refresh finished for ${requests.size} catalogs, " +
                    "${cachedSections.size} cached sections in ${refreshStartedAt.elapsedNow()}"
            }
            ensureCollectionHeroFallback(
                addons = activeAddons,
                forceRefresh = force,
                refreshSources = true,
                requestKey = requestKey,
            )
        }
    }

    /** Re-publish the current state (used when personal rows finish building). */
    internal fun republish() {
        publishCurrentState(isLoading = _uiState.value.isLoading, requestKey = currentRequestKey)
    }

    fun applyCurrentSettings() {
        publishCurrentState(
            isLoading = _uiState.value.isLoading,
            requestKey = currentRequestKey,
        )
        ensureCollectionHeroFallback(
            addons = AddonRepository.uiState.value.addons.enabledAddons(),
            forceRefresh = false,
            refreshSources = false,
            requestKey = currentRequestKey,
        )
    }

    fun clear() {
        refreshSequence.incrementAndGet()
        requestedRefreshSignature = null
        activeJob?.cancel()
        activeJob = null
        activeRequestKey = null
        currentRequestKey = null
        currentDefinitions = emptyList()
        currentAddonSignature = null
        cachedSections = emptyMap()
        cachedCollectionHeroItems = emptyList()
        collectionHeroJob?.cancel()
        collectionHeroJob = null
        collectionHeroRequestKey = null
        lastPublishedCatalogHeroEmpty = true
        lastErrorMessage = null
        _uiState.value = HomeUiState()
    }

    /**
     * Cancel work owned by the outgoing profile but retain public catalog pages.
     * The next refresh filters these by the new profile's exact catalog definitions
     * and republishes matching pages immediately before revalidating them.
     */
    fun prepareForProfileSwitch() {
        refreshSequence.incrementAndGet()
        requestedRefreshSignature = null
        activeJob?.cancel()
        activeJob = null
        activeRequestKey = null
        currentRequestKey = null
        // Keep the last public catalog definition set alongside its cached pages.
        // refresh() reuses it only when the new profile has the same addon signature.
        collectionHeroJob?.cancel()
        collectionHeroJob = null
        collectionHeroRequestKey = null
        cachedCollectionHeroItems = emptyList()
        lastPublishedCatalogHeroEmpty = true
        lastErrorMessage = null
        _uiState.value = HomeUiState()
    }

    private fun publishCurrentState(
        isLoading: Boolean,
        requestKey: String?,
    ) {
        val snapshot = HomeCatalogSettingsRepository.snapshot()
        val preferences = snapshot.preferences
        val todayIsoDate = if (snapshot.hideUnreleasedContent) CurrentDateProvider.todayIsoDate() else null
        fun HomeCatalogSection.withReleaseFilter(): HomeCatalogSection =
            if (todayIsoDate == null) this else filterReleasedItems(todayIsoDate)

        val sections = currentDefinitions
            .sortedBy { definition -> preferences[definition.key]?.order ?: Int.MAX_VALUE }
            .mapNotNull { definition ->
                val preference = preferences[definition.key]
                if (preference?.enabled == false) return@mapNotNull null

                val section = cachedSections[definition.cacheKey]?.withReleaseFilter() ?: return@mapNotNull null
                if (section.items.isEmpty()) return@mapNotNull null
                val customTitle = preference?.customTitle.orEmpty()
                section.copy(
                    title = customTitle.ifBlank { definition.titleFor(snapshot.showCatalogType) },
                )
            }

        val catalogHeroItems = if (snapshot.heroEnabled) {
            val heroRandom = Random((requestKey?.hashCode() ?: 0).absoluteValue + 1)
            currentDefinitions
                .filter { definition -> preferences[definition.key]?.heroSourceEnabled != false }
                .mapNotNull { definition -> cachedSections[definition.cacheKey] }
                .map { section -> section.withReleaseFilter() }
                .flatMap { section -> section.items }
                .distinctBy { item -> "${item.type}:${item.id}" }
                .shuffled(heroRandom)
                .take(HOME_HERO_ITEM_LIMIT)
        } else {
            emptyList()
        }
        lastPublishedCatalogHeroEmpty = snapshot.heroEnabled && catalogHeroItems.isEmpty()
        val heroItems = if (snapshot.heroEnabled) {
            catalogHeroItems.ifEmpty { cachedCollectionHeroItems }
        } else {
            emptyList()
        }

        val personalSections = PersonalizedHomeRepository.sections.value
            .map { section -> section.withReleaseFilter() }
            .filter { section -> section.items.isNotEmpty() }
        val nextState = HomeUiState(
            isLoading = isLoading,
            heroItems = heroItems,
            // Morrow's own rows replace the plain TMDB catalog rows once they're ready.
            sections = personalSections + if (personalSections.isEmpty()) sections else sections.filterNot { section ->
                listOf("tmdb", "the movie database", "aiometadata", "aio metadata", "cinemeta").any { name ->
                    section.addonName.contains(name, ignoreCase = true) ||
                        section.subtitle.contains(name, ignoreCase = true) ||
                        section.title.contains(name, ignoreCase = true)
                }
            },
            errorMessage = if (sections.isEmpty()) lastErrorMessage else null,
        )
        if (_uiState.value != nextState) _uiState.value = nextState
    }

    private suspend fun HomeCatalogDefinition.toSection(forceRefresh: Boolean): HomeCatalogSection {
        val page = if (isDesktop) {
            fetchDesktopHomePreview(forceRefresh)
        } else {
            fetchCatalogPage(
                manifestUrl = manifestUrl,
                type = type,
                catalogId = catalogId,
                maxItems = HOME_CATALOG_PREVIEW_FETCH_LIMIT,
                forceRefresh = forceRefresh,
            )
        }
        val items = page.items
        if (items.isEmpty()) {
            return HomeCatalogSection(
                key = key,
                title = defaultTitle,
                subtitle = addonName,
                addonName = addonName,
                target = CatalogTarget.Addon(
                    manifestUrl = manifestUrl,
                    contentType = type,
                    catalogId = catalogId,
                    supportsPagination = supportsPagination,
                ),
                items = emptyList(),
                availableItemCount = 0,
                hasMore = false,
            )
        }

        return HomeCatalogSection(
            key = key,
            title = defaultTitle,
            subtitle = addonName,
            addonName = addonName,
            target = CatalogTarget.Addon(
                manifestUrl = manifestUrl,
                contentType = type,
                catalogId = catalogId,
                supportsPagination = supportsPagination,
            ),
            items = items,
            availableItemCount = page.rawItemCount,
            hasMore = supportsPagination && page.nextSkip != null,
        )
    }

    private suspend fun HomeCatalogDefinition.fetchDesktopHomePreview(forceRefresh: Boolean): CatalogPage {
        var items = emptyList<MetaPreview>()
        var rawItemCount = 0
        var nextSkip: Int? = null
        var pagesFetched = 0
        do {
            val page = fetchCatalogPage(
                manifestUrl = manifestUrl,
                type = type,
                catalogId = catalogId,
                skip = nextSkip,
                maxItems = DESKTOP_HOME_CATALOG_PREVIEW_FETCH_LIMIT - items.size,
                forceRefresh = forceRefresh,
            )
            items = mergeCatalogItems(items, page.items)
            rawItemCount += page.rawItemCount
            nextSkip = page.nextSkip
            pagesFetched++
        } while (
            supportsPagination && nextSkip != null && items.size < DESKTOP_HOME_CATALOG_PREVIEW_FETCH_LIMIT &&
            pagesFetched < DESKTOP_HOME_CATALOG_PREVIEW_MAX_PAGES
        )
        return CatalogPage(
            items = items.take(DESKTOP_HOME_CATALOG_PREVIEW_FETCH_LIMIT),
            rawItemCount = rawItemCount,
            nextSkip = nextSkip,
        )
    }

    private fun ensureCollectionHeroFallback(
        addons: List<ManagedAddon>,
        forceRefresh: Boolean,
        refreshSources: Boolean,
        requestKey: String?,
    ) {
        if (!lastPublishedCatalogHeroEmpty) return
        val snapshot = HomeCatalogSettingsRepository.snapshot()
        if (!snapshot.heroEnabled) return
        val collections = enabledCollectionsForHero(snapshot)
        if (collections.isEmpty()) {
            cachedCollectionHeroItems = emptyList()
            collectionHeroRequestKey = null
            return
        }

        val nextRequestKey = collectionHeroRequestKey(
            collections = collections,
            addons = addons,
            snapshot = snapshot,
            requestKey = requestKey,
        )
        if (!refreshSources && collectionHeroRequestKey == nextRequestKey) return

        collectionHeroJob?.cancel()
        collectionHeroRequestKey = nextRequestKey
        cachedCollectionHeroItems = emptyList()
        publishCurrentState(
            isLoading = _uiState.value.isLoading,
            requestKey = requestKey,
        )

        collectionHeroJob = scope.launch {
            val sources = collectionHeroSources(collections)
            val sourceResults = sources.map { source ->
                async {
                    runCatching {
                        source.resolveCollectionHeroItems(
                            addons = addons,
                            forceRefresh = forceRefresh,
                        )
                    }.getOrDefault(emptyList())
                }
            }.awaitAll()
            val random = Random((nextRequestKey.hashCode()).absoluteValue + 7)
            cachedCollectionHeroItems = roundRobinCollectionHeroItems(sourceResults)
                .distinctBy { item -> item.stableKey() }
                .shuffled(random)
                .take(HOME_HERO_ITEM_LIMIT)
            publishCurrentState(
                isLoading = _uiState.value.isLoading,
                requestKey = requestKey,
            )
        }
    }

    private fun enabledCollectionsForHero(snapshot: HomeCatalogSettingsSnapshot): List<Collection> {
        val preferences = snapshot.preferences
        return CollectionRepository.collections.value
            .filter { collection ->
                collection.folders.isNotEmpty() &&
                    preferences["collection_${collection.id}"]?.enabled != false
            }
            .sortedBy { collection ->
                preferences["collection_${collection.id}"]?.order ?: Int.MAX_VALUE
            }
    }

    private fun collectionHeroSources(collections: List<Collection>): List<CollectionSource> =
        collections
            .flatMap { collection -> collection.folders }
            .flatMap { folder -> folder.resolvedSources }
            .take(HOME_COLLECTION_HERO_SOURCE_LIMIT)

    private suspend fun CollectionSource.resolveCollectionHeroItems(
        addons: List<ManagedAddon>,
        forceRefresh: Boolean,
    ): List<MetaPreview> {
        val page = when {
            isTmdb -> TmdbCollectionSourceResolver.resolve(source = this, page = 1)
            isTrakt -> TraktPublicListSourceResolver.resolve(source = this, page = 1)
            else -> {
                val catalogSource = addonCatalogSource() ?: return emptyList()
                val resolvedCatalog = addons.findCollectionCatalog(catalogSource) ?: return emptyList()
                fetchCatalogPage(
                    manifestUrl = resolvedCatalog.addon.manifestUrl,
                    type = catalogSource.type,
                    catalogId = catalogSource.catalogId,
                    genre = catalogSource.genre,
                    maxItems = HOME_COLLECTION_HERO_SOURCE_ITEM_LIMIT,
                    forceRefresh = forceRefresh,
                )
            }
        }
        val items = page.items
        return if (HomeCatalogSettingsRepository.snapshot().hideUnreleasedContent) {
            items.filterReleasedItems(CurrentDateProvider.todayIsoDate())
        } else {
            items
        }
    }

    private fun roundRobinCollectionHeroItems(sourceResults: List<List<MetaPreview>>): List<MetaPreview> {
        val iterators = sourceResults.filter { it.isNotEmpty() }.map { it.iterator() }
        if (iterators.isEmpty()) return emptyList()
        val merged = mutableListOf<MetaPreview>()
        var hasMore = true
        while (hasMore && merged.size < HOME_COLLECTION_HERO_SOURCE_LIMIT * HOME_COLLECTION_HERO_SOURCE_ITEM_LIMIT) {
            hasMore = false
            iterators.forEach { iterator ->
                if (iterator.hasNext()) {
                    merged.add(iterator.next())
                    hasMore = true
                }
            }
        }
        return merged
    }

    private fun collectionHeroRequestKey(
        collections: List<Collection>,
        addons: List<ManagedAddon>,
        snapshot: HomeCatalogSettingsSnapshot,
        requestKey: String?,
    ): String = buildString {
        append(requestKey.orEmpty())
        append("|hideUnreleased=")
        append(snapshot.hideUnreleasedContent)
        append("|collections=")
        collections.forEach { collection ->
            val preference = snapshot.preferences["collection_${collection.id}"]
            append(collection.id)
            append(":")
            append(preference?.order ?: Int.MAX_VALUE)
            append(":")
            collection.folders.forEach { folder ->
                append(folder.id)
                append("[")
                folder.resolvedSources.forEach { source ->
                    append(collectionSourceKey(source))
                    append(",")
                }
                append("]")
            }
            append(";")
        }
        append("|addons=")
        addons.forEach { addon ->
            append(addon.manifest?.id.orEmpty())
            append(":")
            append(addon.manifestUrl)
            append(":")
            append(addon.manifest?.catalogs?.size ?: 0)
            append(";")
        }
    }

    private fun collectionSourceKey(source: CollectionSource): String =
        source.catalogRouteKey()
}

private const val HOME_HERO_ITEM_LIMIT = 8
private val RECENT_SECTION_REUSE = kotlin.time.Duration.parse("90s")
private const val HOME_COLLECTION_HERO_SOURCE_LIMIT = 6
private const val HOME_COLLECTION_HERO_SOURCE_ITEM_LIMIT = 8
private const val HOME_CATALOG_FETCH_BATCH_SIZE = 4
private const val DESKTOP_HOME_CATALOG_FETCH_CONCURRENCY = 8
private const val HOME_CATALOG_PREVIEW_FETCH_LIMIT = 18
// Keep the desktop first paint to the same compact preview as other targets. Long
// paged walks belong to the catalog screen, not the initial Home refresh.
private const val DESKTOP_HOME_CATALOG_PREVIEW_FETCH_LIMIT = HOME_CATALOG_PREVIEW_FETCH_LIMIT
private const val DESKTOP_HOME_CATALOG_PREVIEW_MAX_PAGES = 2

private fun prioritizeDefinitions(
    definitions: List<HomeCatalogDefinition>,
    snapshot: HomeCatalogSettingsSnapshot,
): List<HomeCatalogDefinition> {
    val orderedDefinitions = definitions.sortedBy { definition ->
        snapshot.preferences[definition.key]?.order ?: Int.MAX_VALUE
    }
    val (priority, remainder) = orderedDefinitions.partition { definition ->
        val preference = snapshot.preferences[definition.key]
        if (preference == null) {
            true
        } else {
            preference.enabled || (snapshot.heroEnabled && preference.heroSourceEnabled)
        }
    }
    return priority + remainder
}
