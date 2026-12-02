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
            .take(16)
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
        val seeds = history.take(8).map { entry ->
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
        val languageCounts = details.filterNotNull()
            .mapNotNull { it["original_language"]?.jsonPrimitive?.contentOrNull }
            .groupingBy { it }.eachCount()
        val topLanguages = languageCounts.entries.sortedByDescending { it.value }.map { it.key }
            .filter { it != "en" }.take(2)
        val seen = seeds.mapTo(mutableSetOf()) { "${it.type}:${it.tmdbId}" }
        val year = today.take(4).toIntOrNull() ?: 2026
        val monthDay = today.drop(4) // "-MM-DD"

        // Netflix-style mix: a "Because you watched" row for each recent title, interleaved with
        // Top 10s, new releases, taste-based genre and language rows and a few discovery rows.
        val tvGenresParam = topGenres.joinToString("|") { tvGenreFor(it).toString() }
        val because = seeds.map { seed ->
            async {
                row(
                    key = "because:${seed.type}:${seed.tmdbId}",
                    title = "Because you watched ${seed.title}",
                    url = "$TMDB/${seed.type}/${seed.tmdbId}/recommendations?api_key=$key",
                    defaultType = seed.type,
                    exclude = seen,
                )
            }
        }
        // Animation is covered by the anime row; as a genre row it surfaced kids cartoons.
        val genreRows = topGenres.filterNot { it == 16 }.mapIndexed { index, genre ->
            val asTv = index % 2 == 0
            async {
                row(
                    key = "genre:$genre:$asTv",
                    title = genreRowTitle(genre, asTv),
                    url = if (asTv) {
                        "$TMDB/discover/tv?api_key=$key&with_genres=${tvGenreFor(genre)}&sort_by=popularity.desc&vote_count.gte=150"
                    } else {
                        "$TMDB/discover/movie?api_key=$key&with_genres=$genre&sort_by=popularity.desc&vote_count.gte=300"
                    },
                    defaultType = if (asTv) "tv" else "movie",
                    exclude = seen,
                    shuffleSeed = dayIndex + index,
                )
            }
        }
        val languageRows = topLanguages.map { lang ->
            async {
                row(
                    key = "lang:$lang",
                    title = languageRowTitle(lang),
                    url = "$TMDB/discover/tv?api_key=$key&with_original_language=$lang&sort_by=popularity.desc&vote_count.gte=50",
                    defaultType = "tv",
                    exclude = seen,
                    shuffleSeed = dayIndex,
                )
            }
        }
        val top10Tv = async { row("top10tv", "Top 10 TV Shows Today", "$TMDB/trending/tv/day?api_key=$key", "tv", seen, limit = 10) }
        val top10Movies = async { row("top10movies", "Top 10 Movies Today", "$TMDB/trending/movie/day?api_key=$key", "movie", seen, limit = 10) }
        val newReleases = async { row("new", "New Releases", "$TMDB/movie/now_playing?api_key=$key", "movie", seen) }
        val newEpisodes = async { row("newtv", "New Episodes This Week", "$TMDB/tv/on_the_air?api_key=$key", "tv", seen) }
        val topPicks = if (topGenres.isNotEmpty()) async {
            row(
                key = "toppicks",
                title = "Today's Top Picks for You",
                url = "$TMDB/discover/movie?api_key=$key&with_genres=${topGenres.joinToString("|")}&sort_by=vote_average.desc" +
                    "&vote_count.gte=800&page=${1 + dayIndex % 5}",
                defaultType = "movie",
                exclude = seen,
                shuffleSeed = dayIndex,
            )
        } else null
        val anime = async {
            row(
                key = "anime",
                title = if (watchesAnime) "Top Anime for You" else "Japanese Anime",
                url = "$TMDB/discover/tv?api_key=$key&with_genres=16&with_origin_country=JP&sort_by=popularity.desc&vote_count.gte=100",
                defaultType = "tv",
                exclude = seen,
            )
        }
        val hooked = async {
            row(
                key = "hooked",
                title = "Hooked from the First Episode",
                url = "$TMDB/discover/tv?api_key=$key&sort_by=vote_average.desc&vote_count.gte=1500&page=${1 + dayIndex % 3}" +
                    (if (topGenres.isNotEmpty()) "&with_genres=$tvGenresParam" else ""),
                defaultType = "tv",
                exclude = seen,
                shuffleSeed = dayIndex,
            )
        }
        val rewatch = async {
            row(
                key = "rewatch",
                title = "Worth Rewatching",
                url = "$TMDB/discover/movie?api_key=$key&sort_by=vote_average.desc&vote_count.gte=400" +
                    "&primary_release_date.gte=${year - 2}$monthDay&primary_release_date.lte=${year - 1}$monthDay" +
                    (if (topGenres.isNotEmpty()) "&with_genres=${topGenres.joinToString("|")}" else ""),
                defaultType = "movie",
                exclude = seen,
            )
        }
        val stillWorthIt = async {
            row(
                key = "stillworthit",
                title = "Shows Still Worth It After 10 Years",
                url = "$TMDB/discover/tv?api_key=$key&sort_by=popularity.desc&vote_count.gte=2000&first_air_date.lte=${year - 10}-12-31",
                defaultType = "tv",
                exclude = seen,
                shuffleSeed = dayIndex,
            )
        }
        val loveThese = async {
            row(
                key = "lovethese",
                title = "We Think You\u2019ll Love These",
                url = "$TMDB/discover/movie?api_key=$key&sort_by=vote_average.desc&vote_count.gte=3000&page=${1 + dayIndex % 3}" +
                    (if (topGenres.isNotEmpty()) "&with_genres=${topGenres.first()}" else ""),
                defaultType = "movie",
                exclude = seen,
                shuffleSeed = dayIndex,
            )
        }
        // Interleave so the same kind of row never appears twice in a row.
        val discovery = listOfNotNull(
            top10Tv, newReleases, genreRows.getOrNull(0), top10Movies, languageRows.getOrNull(0),
            topPicks, anime, genreRows.getOrNull(1), newEpisodes, hooked, languageRows.getOrNull(1),
            genreRows.getOrNull(2), stillWorthIt, rewatch, loveThese,
        )
        val rowJobs = buildList {
            for (i in 0 until maxOf(because.size, discovery.size)) {
                because.getOrNull(i)?.let(::add)
                discovery.getOrNull(i)?.let(::add)
            }
        }
        val rows = rowJobs.awaitAll().filterNotNull()
        // Personal rows first, then discovery; drop items repeated in earlier rows.
        val used = mutableSetOf<String>()
        rows.mapNotNull { section ->
            val unique = section.items.filter { used.add(it.stableKey()) }
            val minimum = if (section.title.startsWith("Top 10")) 5 else 6
            if (unique.size < minimum) null else section.copy(items = unique, availableItemCount = unique.size)
        }
    }

    private fun tvGenreFor(genre: Int): Int = when (genre) {
        28, 12 -> 10759
        878, 14 -> 10765
        10752 -> 10768
        else -> genre
    }

    private fun genreRowTitle(genre: Int, tv: Boolean): String = when (genre) {
        28 -> if (tv) "Action-Packed TV Shows" else "Adrenaline Rush Movies"
        12 -> if (tv) "Adventure TV Shows" else "Epic Adventure Movies"
        16 -> if (tv) "Animated Series" else "Animated Movies"
        35 -> if (tv) "Feel-Good Comedy Shows" else "Funny People, Funny Stories"
        80 -> if (tv) "Criminal Investigation TV Dramas" else "Crime Thrillers"
        99 -> "Gripping Documentaries"
        18 -> if (tv) "Bingeworthy TV Dramas" else "Moving Dramas"
        10751 -> "For the Kid in All of Us"
        14, 10765 -> if (tv) "Supernatural Fantasy TV" else "Fantasy Worlds"
        27 -> if (tv) "Horror Series" else "For Die-Hard Horror Fans"
        9648 -> if (tv) "Mystery TV Shows" else "Mind-Bending Mysteries"
        10749 -> if (tv) "Romantic TV Shows" else "Romantic Favorites"
        878 -> if (tv) "Sci-Fi TV Shows" else "Sci-Fi Movies"
        53 -> if (tv) "Suspenseful TV Shows" else "Edge-of-Your-Seat Thrillers"
        10752, 10768 -> "War & Politics"
        else -> "${genreNames[genre] ?: "Popular"} ${if (tv) "TV Shows" else "Movies"}"
    }

    private fun languageRowTitle(lang: String): String = when (lang) {
        "ko" -> "Korean TV Shows"
        "ja" -> "Japanese TV Shows & Anime"
        "hi" -> "Hindi-Language TV"
        "es" -> "Spanish-Language TV"
        "zh", "cn" -> "Chinese TV Dramas"
        "tr" -> "Turkish TV Dramas"
        "th" -> "Thai TV Shows"
        "fr" -> "French TV Shows"
        "de" -> "German TV Shows"
        "ta", "te", "ml" -> "South Indian TV Shows"
        else -> "International TV Shows"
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
        limit: Int = ROW_LIMIT,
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
        items = items.take(limit)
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
