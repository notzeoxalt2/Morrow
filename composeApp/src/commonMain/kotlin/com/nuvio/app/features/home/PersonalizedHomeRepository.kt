package com.nuvio.app.features.home

import co.touchlab.kermit.Logger
import com.nuvio.app.features.addons.httpGetText
import com.nuvio.app.features.catalog.CatalogTarget
import com.nuvio.app.features.tmdb.TmdbService
import com.nuvio.app.features.tmdb.TmdbSettingsRepository
import com.nuvio.app.features.watchprogress.CurrentDateProvider
import com.nuvio.app.features.watchprogress.WatchProgressEntry
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Netflix-style personal rows built from the viewer's own watch history:
 * "Because you watched …", "Today's Top Picks for You", "Worth Rewatching",
 * "Top Anime for You", plus a few discovery rows. Rows are built in the
 * background and published to [HomeRepository], so Home never waits on them.
 */
object PersonalizedHomeRepository {
    private val log = Logger.withTag("PersonalizedHome")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val json = Json { ignoreUnknownKeys = true }
    private const val TMDB = "https://api.themoviedb.org/3"
    private const val POSTER = "https://image.tmdb.org/t/p/w342"
    private const val BACKDROP = "https://image.tmdb.org/t/p/w1280"
    private const val ROW_LIMIT = 20
    private const val REFRESH_INTERVAL_MS = 30 * 60 * 1000L

    private val _sections = MutableStateFlow<List<HomeCatalogSection>>(emptyList())
    val sections: StateFlow<List<HomeCatalogSection>> = _sections.asStateFlow()

    private var job: Job? = null
    private var lastSignature: String? = null
    private var lastBuiltAtMs: Long = 0L

    private val genreNames = mapOf(
        28 to "Action", 12 to "Adventure", 16 to "Animation", 35 to "Comedy", 80 to "Crime",
        99 to "Documentary", 18 to "Drama", 10751 to "Family", 14 to "Fantasy", 36 to "History",
        27 to "Horror", 10402 to "Music", 9648 to "Mystery", 10749 to "Romance", 878 to "Sci-Fi",
        53 to "Thriller", 10752 to "War", 37 to "Western", 10759 to "Action & Adventure",
        10765 to "Sci-Fi & Fantasy", 10768 to "War & Politics",
    )

    /** Rebuild when the watch history changed or the rows are stale. Cheap to call often. */
    fun refresh(nowMs: Long, force: Boolean = false) {
        val history = WatchProgressRepository.uiState.value.entries
            .sortedByDescending { it.lastUpdatedEpochMs }
            .distinctBy { it.parentMetaId }
            .take(12)
        val signature = CurrentDateProvider.todayIsoDate() + "|" +
            history.joinToString(",") { it.parentMetaId }
        val fresh = nowMs - lastBuiltAtMs < REFRESH_INTERVAL_MS
        if (!force && signature == lastSignature && fresh && _sections.value.isNotEmpty()) return
        if (job?.isActive == true && signature == lastSignature) return
        lastSignature = signature
        job?.cancel()
        job = scope.launch {
            val built = runCatching { build(history) }
                .onFailure { if (it is CancellationException) throw it; log.w(it) { "Personal rows failed" } }
                .getOrNull()
                .orEmpty()
            log.i { "Built ${built.size} personal rows from ${history.size} watched titles" }
            if (built.isNotEmpty()) {
                lastBuiltAtMs = nowMs
                _sections.value = built
                HomeRepository.republish()
            }
        }
    }

    private data class Seed(val title: String, val tmdbId: String, val type: String)

    private suspend fun build(history: List<WatchProgressEntry>): List<HomeCatalogSection> = coroutineScope {
        val key = TmdbSettingsRepository.effectiveApiKey().ifBlank { TmdbService.DEFAULT_TMDB_API_KEY }
        val today = CurrentDateProvider.todayIsoDate()
        val dayIndex = today.filter(Char::isDigit).takeLast(4).toIntOrNull() ?: 0

        // Resolve TMDB ids of the most recently watched titles.
        val seeds = history.take(6).map { entry ->
            async {
                val type = if (entry.parentMetaType.equals("movie", true)) "movie" else "tv"
                val id = withTimeoutOrNull(4_000L) {
                    runCatching { TmdbService.ensureTmdbId(entry.parentMetaId, type) }.getOrNull()
                }
                id?.let { Seed(entry.title, it, type) }
            }
        }.awaitAll().filterNotNull()

        // Genre taste profile from what was watched.
        val details = seeds.map { seed -> async { fetch("$TMDB/${seed.type}/${seed.tmdbId}?api_key=$key") } }.awaitAll()
        val genreCounts = mutableMapOf<Int, Int>()
        details.filterNotNull().forEach { d ->
            d["genres"]?.jsonArray?.forEach { g -> g.jsonObject["id"]?.jsonPrimitive?.intOrNull?.let { genreCounts[it] = (genreCounts[it] ?: 0) + 1 } }
        }
        val topGenres = genreCounts.entries.sortedByDescending { it.value }.map { it.key }.take(3)
        val watchesAnime = details.filterNotNull().any { d ->
            d["genres"]?.jsonArray?.any { it.jsonObject["id"]?.jsonPrimitive?.intOrNull == 16 } == true &&
                (d["original_language"]?.jsonPrimitive?.contentOrNull == "ja")
        }
        val seen = seeds.mapTo(mutableSetOf()) { "${it.type}:${it.tmdbId}" }
        val year = today.take(4).toIntOrNull() ?: 2026
        val monthDay = today.drop(4) // "-MM-DD"

        val rowJobs = buildList {
            // 1-2) Because you watched …
            seeds.take(2).forEach { seed ->
                add(async {
                    row(
                        key = "because:${seed.type}:${seed.tmdbId}",
                        title = "Because you watched ${seed.title}",
                        url = "$TMDB/${seed.type}/${seed.tmdbId}/recommendations?api_key=$key",
                        defaultType = seed.type,
                        exclude = seen,
                    )
                })
            }
            // 3) Today's Top Picks for You — taste genres, rotating daily.
            if (topGenres.isNotEmpty()) {
                val movieGenres = topGenres.joinToString("|")
                add(async {
                    row(
                        key = "toppicks",
                        title = "Today's Top Picks for You",
                        url = "$TMDB/discover/movie?api_key=$key&with_genres=$movieGenres&sort_by=vote_average.desc" +
                            "&vote_count.gte=800&page=${1 + dayIndex % 5}",
                        defaultType = "movie",
                        exclude = seen,
                        shuffleSeed = dayIndex,
                    )
                })
                val tvGenres = topGenres.joinToString("|") { if (it == 28 || it == 12) "10759" else if (it == 878 || it == 14) "10765" else "$it" }
                add(async {
                    row(
                        key = "tastyshows",
                        title = "${genreNames[topGenres.first()] ?: "Top"} Shows You'll Love",
                        url = "$TMDB/discover/tv?api_key=$key&with_genres=$tvGenres&sort_by=popularity.desc&vote_count.gte=200",
                        defaultType = "tv",
                        exclude = seen,
                    )
                })
            }
            // 4) Worth Rewatching — well-rated movies released about a year ago.
            add(async {
                row(
                    key = "rewatch",
                    title = "Worth Rewatching",
                    url = "$TMDB/discover/movie?api_key=$key&sort_by=vote_average.desc&vote_count.gte=400" +
                        "&primary_release_date.gte=${year - 2}$monthDay&primary_release_date.lte=${year - 1}$monthDay" +
                        (if (topGenres.isNotEmpty()) "&with_genres=${topGenres.joinToString("|")}" else ""),
                    defaultType = "movie",
                    exclude = seen,
                )
            })
            // 5) Anime for You (or a general anime row).
            add(async {
                row(
                    key = "anime",
                    title = if (watchesAnime) "Top Anime for You" else "Popular Anime",
                    url = "$TMDB/discover/tv?api_key=$key&with_genres=16&with_origin_country=JP&sort_by=popularity.desc&vote_count.gte=100",
                    defaultType = "tv",
                    exclude = seen,
                )
            })
            // 6) Trending Now / New This Week / Top 10 style discovery rows.
            add(async { row("trending", "Trending Now", "$TMDB/trending/all/day?api_key=$key", "movie", seen) })
            add(async { row("newweek", "New on Morrow This Week", "$TMDB/trending/all/week?api_key=$key", "movie", seen, shuffleSeed = dayIndex) })
            add(async {
                row(
                    key = "hidden",
                    title = "Critically Acclaimed",
                    url = "$TMDB/discover/movie?api_key=$key&sort_by=vote_average.desc&vote_count.gte=3000&page=${1 + dayIndex % 3}",
                    defaultType = "movie",
                    exclude = seen,
                    shuffleSeed = dayIndex,
                )
            })
        }
        val rows = rowJobs.awaitAll().filterNotNull()
        // Personal rows first, then discovery; drop items repeated in earlier rows.
        val used = mutableSetOf<String>()
        rows.mapNotNull { section ->
            val unique = section.items.filter { used.add(it.stableKey()) }
            if (unique.size < 6) null else section.copy(items = unique, availableItemCount = unique.size)
        }
    }

    private suspend fun fetch(url: String): JsonObject? = withTimeoutOrNull(6_000L) {
        runCatching { json.parseToJsonElement(httpGetText(url, 6_000L)).jsonObject }.getOrNull()
    }

    private suspend fun row(
        key: String,
        title: String,
        url: String,
        defaultType: String,
        exclude: Set<String>,
        shuffleSeed: Int? = null,
    ): HomeCatalogSection? {
        val results = fetch(url)?.get("results") as? JsonArray ?: return null
        var items = results.mapNotNull { element ->
            val o = element as? JsonObject ?: return@mapNotNull null
            val type = o["media_type"]?.jsonPrimitive?.contentOrNull ?: defaultType
            if (type != "movie" && type != "tv") return@mapNotNull null
            val id = o["id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            if ("$type:$id" in exclude) return@mapNotNull null
            val poster = o["poster_path"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val name = (o["title"] ?: o["name"])?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val date = (o["release_date"] ?: o["first_air_date"])?.jsonPrimitive?.contentOrNull
            MetaPreview(
                id = "tmdb:$id",
                type = if (type == "tv") "series" else "movie",
                name = name,
                poster = "$POSTER$poster",
                banner = o["backdrop_path"]?.jsonPrimitive?.contentOrNull?.let { "$BACKDROP$it" },
                description = o["overview"]?.jsonPrimitive?.contentOrNull,
                releaseInfo = date?.take(4),
                rawReleaseDate = date,
                popularity = o["popularity"]?.jsonPrimitive?.doubleOrNull,
                voteCount = o["vote_count"]?.jsonPrimitive?.intOrNull,
                imdbRating = o["vote_average"]?.jsonPrimitive?.doubleOrNull?.let { r -> ((r * 10).toInt() / 10.0).toString() },
                genres = o["genre_ids"]?.jsonArray?.mapNotNull { g -> g.jsonPrimitive.intOrNull?.let(genreNames::get) }.orEmpty(),
            )
        }
        if (shuffleSeed != null) items = items.shuffled(kotlin.random.Random(shuffleSeed))
        items = items.take(ROW_LIMIT)
        if (items.isEmpty()) return null
        return HomeCatalogSection(
            key = "morrow-for-you:$key",
            title = title,
            subtitle = "",
            addonName = "Morrow",
            target = CatalogTarget.Addon(
                manifestUrl = "morrow://for-you",
                contentType = when {
                    items.all { it.type == "series" } -> "series"
                    items.all { it.type == "movie" } -> "movie"
                    else -> "mixed"
                },
                catalogId = key,
            ),
            items = items,
            availableItemCount = items.size,
            hasMore = false,
        )
    }
}
