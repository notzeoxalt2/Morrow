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
    private const val PERSONAL_ROW_PREFIX = "morrow-for-you:"
    internal const val ANIME_ROW_PREFIX = "morrow-anime:"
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
        // The set of titles (not their order), so watching more of the same show doesn't rebuild Home.
        val signature = CurrentDateProvider.todayIsoDate() + "|" +
            history.map { it.parentMetaId }.sorted().joinToString(",")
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

    /**
     * Light starting taste so one show can't take over Home: a title adds 1 to each of its genres,
     * these add a little everywhere, so the profile only shifts once several titles agree.
     */
    private val genrePrior = mapOf(18 to 1.6, 28 to 1.6, 35 to 1.4, 53 to 1.2, 80 to 1.0, 12 to 1.0, 878 to 0.8, 9648 to 0.7)

    /** Never suggested (talk, news, reality, soap); kids only when the viewer watches kids titles. */
    private val blockedGenres = setOf(10763, 10764, 10767, 10766)
    private val kidsGenres = setOf(10762, 10751)

    private suspend fun build(history: List<WatchProgressEntry>): List<HomeCatalogSection> = coroutineScope {
        val key = TmdbSettingsRepository.effectiveApiKey().ifBlank { TmdbService.DEFAULT_TMDB_API_KEY }
        val today = CurrentDateProvider.todayIsoDate()
        val dayIndex = today.filter(Char::isDigit).takeLast(4).toIntOrNull() ?: 0

        // Resolve TMDB ids of the watched titles (most recent first).
        val seeds = history.take(12).map { entry ->
            async {
                val type = if (entry.parentMetaType.equals("movie", true)) "movie" else "tv"
                val id = withTimeoutOrNull(4_000L) {
                    runCatching { TmdbService.ensureTmdbId(entry.parentMetaId, type) }.getOrNull()
                }
                id?.let { Seed(entry.title, it, type) }
            }
        }.awaitAll().filterNotNull()

        // Taste profile: recency-weighted genres on top of a light prior.
        val details = seeds.map { seed -> async { fetch("$TMDB/${seed.type}/${seed.tmdbId}?api_key=$key") } }.awaitAll()
        val genreScore = genrePrior.toMutableMap()
        details.forEachIndexed { index, d ->
            val weight = 1.0 / (1.0 + index * 0.15)
            d?.get("genres")?.jsonArray?.forEach { g ->
                g.jsonObject["id"]?.jsonPrimitive?.intOrNull?.let { genreScore[it] = (genreScore[it] ?: 0.0) + weight }
            }
        }
        val topGenres = genreScore.entries.filterNot { it.key == 16 || it.key in blockedGenres || it.key in kidsGenres }
            .sortedByDescending { it.value }.map { it.key }.take(3)
        val watchesAnime = details.filterNotNull().any { d ->
            d["genres"]?.jsonArray?.any { it.jsonObject["id"]?.jsonPrimitive?.intOrNull == 16 } == true &&
                (d["original_language"]?.jsonPrimitive?.contentOrNull == "ja")
        }
        val watchesKids = details.filterNotNull().count { d ->
            d["genres"]?.jsonArray?.any { it.jsonObject["id"]?.jsonPrimitive?.intOrNull in kidsGenres } == true
        } >= 2
        // A language row needs at least two watched titles in that language.
        val topLanguages = details.filterNotNull()
            .mapNotNull { it["original_language"]?.jsonPrimitive?.contentOrNull }
            .groupingBy { it }.eachCount()
            .filter { (lang, count) -> lang != "en" && lang != "ja" && count >= 2 }
            .entries.sortedByDescending { it.value }.map { it.key }.take(2)
        val seen = seeds.mapTo(mutableSetOf()) { "${it.type}:${it.tmdbId}" }
        val year = today.take(4).toIntOrNull() ?: 2026
        val monthDay = today.drop(4) // "-MM-DD"
        val page3 = 1 + dayIndex % 3
        val tvGenresParam = topGenres.joinToString("|") { tvGenreFor(it).toString() }
        val movieGenresParam = topGenres.joinToString("|")
        fun r(
            key: String, title: String, url: String, type: String,
            shuffle: Int? = dayIndex, limit: Int = ROW_LIMIT, minVotes: Int = 80, minRating: Double = 6.0,
        ) = async { row(key, title, url, type, seen, shuffle, limit, minVotes, minRating, watchesKids) }

        // "Because you watched" for the 3 most recent titles only; recommendations are noisy for
        // obscure titles, so they fall back to "similar".
        val because = seeds.take(3).map { seed ->
            async {
                row(
                    key = "because:${seed.type}:${seed.tmdbId}",
                    title = "Because you watched ${seed.title}",
                    url = "$TMDB/${seed.type}/${seed.tmdbId}/recommendations?api_key=$key",
                    defaultType = seed.type, exclude = seen, minVotes = 150, minRating = 6.3, allowKids = watchesKids,
                ) ?: row(
                    key = "because:${seed.type}:${seed.tmdbId}",
                    title = "More like ${seed.title}",
                    url = "$TMDB/${seed.type}/${seed.tmdbId}/similar?api_key=$key",
                    defaultType = seed.type, exclude = seen, minVotes = 150, minRating = 6.3, allowKids = watchesKids,
                )
            }
        }
        val genreRows = topGenres.mapIndexed { index, genre ->
            val asTv = index % 2 == 0
            r(
                key = "genre:$genre:$asTv",
                title = genreRowTitle(genre, asTv),
                url = if (asTv) "$TMDB/discover/tv?api_key=$key&with_genres=${tvGenreFor(genre)}&sort_by=popularity.desc&vote_count.gte=300"
                else "$TMDB/discover/movie?api_key=$key&with_genres=$genre&sort_by=popularity.desc&vote_count.gte=800",
                type = if (asTv) "tv" else "movie",
                shuffle = dayIndex + index,
            )
        }
        val languageRows = topLanguages.map { lang ->
            r("lang:$lang", languageRowTitle(lang),
                "$TMDB/discover/tv?api_key=$key&with_original_language=$lang&sort_by=popularity.desc&vote_count.gte=100", "tv")
        }
        val top10Tv = r("top10tv", "Top 10 TV Shows Today", "$TMDB/trending/tv/day?api_key=$key", "tv", shuffle = null, limit = 10, minVotes = 20, minRating = 0.0)
        val top10Movies = r("top10movies", "Top 10 Movies Today", "$TMDB/trending/movie/day?api_key=$key", "movie", shuffle = null, limit = 10, minVotes = 20, minRating = 0.0)
        val trendingWeek = r("trendingweek", "Popular on Morrow", "$TMDB/trending/all/week?api_key=$key", "movie", minVotes = 50)
        val newReleases = r("new", "New Releases", "$TMDB/movie/now_playing?api_key=$key", "movie", shuffle = null, minVotes = 30, minRating = 5.8)
        val newEpisodes = r("newtv", "New Episodes This Week", "$TMDB/tv/on_the_air?api_key=$key&vote_count.gte=100", "tv", minVotes = 100)
        val blockbusters = r("blockbusters", "Blockbuster Movies",
            "$TMDB/discover/movie?api_key=$key&sort_by=revenue.desc&vote_count.gte=3000&page=$page3", "movie")
        val acclaimed = r("acclaimed", "Critically Acclaimed Movies",
            "$TMDB/discover/movie?api_key=$key&sort_by=vote_average.desc&vote_count.gte=5000&page=$page3", "movie", minRating = 7.5)
        val bingeworthy = r("bingeworthy", "Bingeworthy TV Shows",
            "$TMDB/discover/tv?api_key=$key&sort_by=vote_average.desc&vote_count.gte=2500&page=$page3", "tv", minRating = 7.8)
        val indian = r("indian", "Indian Movies",
            "$TMDB/discover/movie?api_key=$key&with_original_language=hi&sort_by=popularity.desc&vote_count.gte=150", "movie")
        val kdrama = r("kdrama", "Korean TV Dramas",
            "$TMDB/discover/tv?api_key=$key&with_original_language=ko&with_genres=18&sort_by=popularity.desc&vote_count.gte=150", "tv")
        val comedies = r("comedies", "Feel-Good Comedies",
            "$TMDB/discover/movie?api_key=$key&with_genres=35&sort_by=popularity.desc&vote_count.gte=1500", "movie")
        val thrills = r("thrills", "Edge-of-Your-Seat Thrillers",
            "$TMDB/discover/movie?api_key=$key&with_genres=53&sort_by=popularity.desc&vote_count.gte=1500", "movie")
        val topPicks = if (topGenres.isNotEmpty()) r("toppicks", "Today's Top Picks for You",
            "$TMDB/discover/movie?api_key=$key&with_genres=$movieGenresParam&sort_by=vote_average.desc&vote_count.gte=1500&page=${1 + dayIndex % 5}",
            "movie", minRating = 7.0) else null
        val anime = r("anime", if (watchesAnime) "Top Anime for You" else "Japanese Anime",
            "$TMDB/discover/tv?api_key=$key&with_genres=16&with_origin_country=JP&sort_by=popularity.desc&vote_count.gte=150", "tv", shuffle = null)
        val hooked = r("hooked", "Hooked from the First Episode",
            "$TMDB/discover/tv?api_key=$key&sort_by=vote_average.desc&vote_count.gte=1500&page=$page3" +
                (if (topGenres.isNotEmpty()) "&with_genres=$tvGenresParam" else ""), "tv", minRating = 7.5)
        val rewatch = r("rewatch", "Worth Rewatching",
            "$TMDB/discover/movie?api_key=$key&sort_by=vote_average.desc&vote_count.gte=600" +
                "&primary_release_date.gte=${year - 2}$monthDay&primary_release_date.lte=${year - 1}$monthDay" +
                (if (topGenres.isNotEmpty()) "&with_genres=$movieGenresParam" else ""), "movie", shuffle = null)
        val stillWorthIt = r("stillworthit", "Shows Still Worth It After 10 Years",
            "$TMDB/discover/tv?api_key=$key&sort_by=popularity.desc&vote_count.gte=2000&first_air_date.lte=${year - 10}-12-31", "tv", minRating = 7.5)
        val loveThese = r("lovethese", "We Think You\u2019ll Love These",
            "$TMDB/discover/movie?api_key=$key&sort_by=vote_average.desc&vote_count.gte=3000&page=$page3" +
                (if (topGenres.isNotEmpty()) "&with_genres=${topGenres.first()}" else ""), "movie", minRating = 7.3)

        // Fixed order (so Home doesn't reshuffle), always starting with a general row; personal rows
        // are spread out between them instead of filling the top of Home.
        val ordered = listOfNotNull(
            top10Tv, because.getOrNull(0), trendingWeek, genreRows.getOrNull(0), top10Movies,
            because.getOrNull(1), blockbusters, topPicks, indian, because.getOrNull(2), anime,
            newReleases, genreRows.getOrNull(1), bingeworthy, languageRows.getOrNull(0), acclaimed,
            newEpisodes, comedies, hooked, genreRows.getOrNull(2), kdrama, thrills,
            languageRows.getOrNull(1), stillWorthIt, rewatch, loveThese,
        )
        val animeRows = animeTabRows(key, today, dayIndex)
        val rows = ordered.awaitAll().filterNotNull()
        // Drop items repeated in earlier rows.
        val used = mutableSetOf<String>()
        val personal = rows.mapNotNull { section ->
            val unique = section.items.filter { used.add(it.stableKey()) }
            val minimum = if (section.title.startsWith("Top 10")) 5 else 8
            if (unique.size < minimum) null else section.copy(items = unique, availableItemCount = unique.size)
        }
        val usedAnime = mutableSetOf<String>()
        val animeSections = animeRows.awaitAll().filterNotNull().mapNotNull { section ->
            val unique = section.items.filter { usedAnime.add(it.stableKey()) }
            if (unique.size < 8) null else section.copy(items = unique, availableItemCount = unique.size)
        }
        animeSections + personal
    }

    /** Popular anime with Hindi dubs (verified TMDB ids), shown first on the Anime tab. */
    private val hindiDubbedAnimeIds = listOf(
        46260, 31910, 95479, 85937, 37854, 60572, 12971, 62715, 13916, 1429, 65930, 73223,
        127532, 114410, 120089, 70881, 63926, 46298, 105009, 67667, 65733, 207468, 240411,
    )

    /**
     * Crunchyroll-style catalogue for the Anime tab: Hindi dubs first, then this season, trending,
     * top rated, genres, movies, classics and cartoons. Keyed [ANIME_ROW_PREFIX] so they appear on
     * the Anime tab only, never on Home.
     */
    private fun kotlinx.coroutines.CoroutineScope.animeTabRows(
        key: String,
        today: String,
        dayIndex: Int,
    ): List<kotlinx.coroutines.Deferred<HomeCatalogSection?>> {
        val jp = "with_genres=16&with_origin_country=JP"
        val year = today.take(4).toIntOrNull() ?: 2026
        val month = today.drop(5).take(2).toIntOrNull() ?: 1
        val seasonStart = (if (month > 4) "$year-${(month - 4).toString().padStart(2, '0')}" else "${year - 1}-${(month + 8).toString().padStart(2, '0')}") + "-01"
        val page3 = 1 + dayIndex % 3
        fun a(rowKey: String, title: String, url: String, type: String = "tv", shuffle: Int? = dayIndex, minVotes: Int = 40, minRating: Double = 6.5) =
            async {
                row(rowKey, title, url, type, emptySet(), shuffle, ROW_LIMIT, minVotes, minRating, allowKids = true, keyPrefix = ANIME_ROW_PREFIX)
            }
        val hindi = async {
            val results = hindiDubbedAnimeIds.map { id ->
                async {
                    fetch("$TMDB/tv/$id?api_key=$key")?.let { o ->
                        // Detail answers list genres as objects; the row parser reads discover-style genre_ids.
                        val genreIds = o["genres"]?.jsonArray?.mapNotNull { it.jsonObject["id"] }.orEmpty()
                        JsonObject(o + ("genre_ids" to JsonArray(genreIds)) + ("media_type" to kotlinx.serialization.json.JsonPrimitive("tv")))
                    }
                }
            }.awaitAll().filterNotNull()
            rowFrom("hindidub", "Popular in Hindi Dub", results, "tv", emptySet(), null, 30, 20, 6.0, true, ANIME_ROW_PREFIX)
        }
        return listOf(
            hindi,
            a("season", "Popular This Season", "$TMDB/discover/tv?api_key=$key&$jp&air_date.gte=$seasonStart&sort_by=popularity.desc", shuffle = null, minVotes = 10, minRating = 0.0),
            a("trending", "Trending Anime", "$TMDB/discover/tv?api_key=$key&$jp&sort_by=popularity.desc&vote_count.gte=100", shuffle = null),
            a("new", "New Anime", "$TMDB/discover/tv?api_key=$key&$jp&first_air_date.gte=${year - 1}-01-01&sort_by=popularity.desc", shuffle = null, minVotes = 15, minRating = 6.0),
            a("toprated", "Top Rated Anime", "$TMDB/discover/tv?api_key=$key&$jp&sort_by=vote_average.desc&vote_count.gte=800", minRating = 7.5),
            a("action", "Action & Adventure Anime", "$TMDB/discover/tv?api_key=$key&with_genres=16,10759&with_origin_country=JP&sort_by=popularity.desc&vote_count.gte=150&page=$page3"),
            a("fantasy", "Fantasy & Isekai", "$TMDB/discover/tv?api_key=$key&with_genres=16,10765&with_origin_country=JP&sort_by=popularity.desc&vote_count.gte=100&page=$page3"),
            a("comedy", "Comedy Anime", "$TMDB/discover/tv?api_key=$key&with_genres=16,35&with_origin_country=JP&sort_by=popularity.desc&vote_count.gte=100"),
            a("drama", "Drama & Romance Anime", "$TMDB/discover/tv?api_key=$key&with_genres=16,18&with_origin_country=JP&sort_by=popularity.desc&vote_count.gte=100"),
            a("mystery", "Mystery & Psychological Anime", "$TMDB/discover/tv?api_key=$key&with_genres=16,9648&with_origin_country=JP&sort_by=popularity.desc&vote_count.gte=60"),
            a("movies", "Anime Movies", "$TMDB/discover/movie?api_key=$key&$jp&sort_by=popularity.desc&vote_count.gte=200", type = "movie"),
            a("classics", "Anime Classics", "$TMDB/discover/tv?api_key=$key&$jp&first_air_date.lte=2009-12-31&sort_by=vote_count.desc&vote_count.gte=300"),
            a("gems", "Hidden Gems", "$TMDB/discover/tv?api_key=$key&$jp&sort_by=vote_average.desc&vote_count.gte=150&vote_count.lte=900&page=$page3", minRating = 7.6),
            a("cartoons", "Cartoon Favourites", "$TMDB/discover/tv?api_key=$key&with_genres=16&with_origin_country=US|IN|GB|FR|CA&sort_by=popularity.desc&vote_count.gte=150", minRating = 6.0),
        )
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
        minVotes: Int = 80,
        minRating: Double = 6.0,
        allowKids: Boolean = false,
        keyPrefix: String = PERSONAL_ROW_PREFIX,
    ): HomeCatalogSection? {
        val results = fetch(url)?.get("results") as? JsonArray ?: return null
        return rowFrom(key, title, results, defaultType, exclude, shuffleSeed, limit, minVotes, minRating, allowKids, keyPrefix)
    }

    private fun rowFrom(
        key: String,
        title: String,
        results: List<kotlinx.serialization.json.JsonElement>,
        defaultType: String,
        exclude: Set<String>,
        shuffleSeed: Int?,
        limit: Int,
        minVotes: Int,
        minRating: Double,
        allowKids: Boolean,
        keyPrefix: String,
    ): HomeCatalogSection? {
        var items = results.mapNotNull { element ->
            val o = element as? JsonObject ?: return@mapNotNull null
            val type = o["media_type"]?.jsonPrimitive?.contentOrNull ?: defaultType
            if (type != "movie" && type != "tv") return@mapNotNull null
            val id = o["id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            if ("$type:$id" in exclude) return@mapNotNull null
            // Quality: skip obscure / low-rated titles, talk & reality shows, and kids titles
            // unless the viewer watches them.
            val votes = o["vote_count"]?.jsonPrimitive?.intOrNull ?: 0
            val rating = o["vote_average"]?.jsonPrimitive?.doubleOrNull ?: 0.0
            if (votes < minVotes || rating < minRating) return@mapNotNull null
            val genreIds = o["genre_ids"]?.jsonArray?.mapNotNull { it.jsonPrimitive.intOrNull }.orEmpty()
            if (genreIds.any { it in blockedGenres }) return@mapNotNull null
            if (!allowKids && genreIds.any { it in kidsGenres }) return@mapNotNull null
            if (o["adult"]?.jsonPrimitive?.contentOrNull == "true") return@mapNotNull null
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
            key = "$keyPrefix$key",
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
