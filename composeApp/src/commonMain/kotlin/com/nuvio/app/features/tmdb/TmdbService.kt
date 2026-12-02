package com.nuvio.app.features.tmdb

import co.touchlab.kermit.Logger
import com.nuvio.app.features.anime.AnimeMetadataService
import com.nuvio.app.features.addons.httpGetText
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

object TmdbService {
    private val log = Logger.withTag("TmdbService")
    private val json = Json { ignoreUnknownKeys = true }
    private val imdbToTmdbCache = linkedMapOf<String, String>()
    private val tmdbToImdbCache = linkedMapOf<String, String>()
    private val cacheMutex = Mutex()

    internal const val DEFAULT_TMDB_API_KEY = "439c478a771f35c05022f9feabcca01c"

    suspend fun ensureTmdbId(videoId: String, mediaType: String, fallbackImdbId: String? = null): String? {
        val apiKey = TmdbSettingsRepository.effectiveApiKey().ifBlank { DEFAULT_TMDB_API_KEY }

        if (Regex("^(anilist|mal|kitsu):", RegexOption.IGNORE_CASE).containsMatchIn(videoId.trim())) {
            val mapping = AnimeMetadataService.getMappingsForLookupId(videoId)?.mappings ?: return null
            mapping.themoviedb_id?.takeIf { it.isNotBlank() && it.all(Char::isDigit) }?.let { return it }
            return mapping.imdb_id?.let { imdbToTmdb(it, mediaType, apiKey) }
        }

        val normalized = normalizeTmdbLookupId(videoId)

        if (normalized.isBlank()) return null
        if (normalized.all(Char::isDigit)) return normalized
        if (normalized.startsWith("tt", ignoreCase = true)) {
            return imdbToTmdb(imdbId = normalized, mediaType = mediaType, apiKey = apiKey)
        }

        // Fallback: use the IMDB ID supplied by the addon's meta response
        val normalizedFallback = fallbackImdbId
            ?.let(::normalizeTmdbLookupId)
            ?.takeIf { it.startsWith("tt", ignoreCase = true) }
        if (normalizedFallback != null) {
            return imdbToTmdb(imdbId = normalizedFallback, mediaType = mediaType, apiKey = apiKey)
        }

        return null
    }

    suspend fun tmdbToImdb(tmdbId: Int, mediaType: String): String? {
        val apiKey = TmdbSettingsRepository.effectiveApiKey().ifBlank { DEFAULT_TMDB_API_KEY }

        val cacheKey = "$tmdbId:${normalizeMediaType(mediaType)}"
        cacheMutex.withLock {
            tmdbToImdbCache[cacheKey]?.let { return it }
        }

        val endpoint = when (normalizeMediaType(mediaType)) {
            "tv" -> "tv/$tmdbId/external_ids"
            else -> "movie/$tmdbId/external_ids"
        }
        var body = fetch<TmdbExternalIdsResponse>(endpoint = endpoint, apiKey = apiKey)
        if (body == null && apiKey != DEFAULT_TMDB_API_KEY) {
            body = fetch<TmdbExternalIdsResponse>(endpoint = endpoint, apiKey = DEFAULT_TMDB_API_KEY)
        }
        val imdbId = body?.imdbId?.trim()?.takeIf(String::isNotBlank) ?: return null

        cacheMutex.withLock {
            tmdbToImdbCache[cacheKey] = imdbId
            imdbToTmdbCache["$imdbId:${normalizeMediaType(mediaType)}"] = tmdbId.toString()
        }
        return imdbId
    }

    private suspend fun imdbToTmdb(imdbId: String, mediaType: String, apiKey: String): String? {
        val normalizedType = normalizeMediaType(mediaType)
        val cacheKey = "$imdbId:$normalizedType"
        cacheMutex.withLock {
            imdbToTmdbCache[cacheKey]?.let { return it }
        }

        val effectiveKey = apiKey.ifBlank { DEFAULT_TMDB_API_KEY }
        var body = fetch<TmdbFindResponse>(
            endpoint = "find/$imdbId",
            apiKey = effectiveKey,
            query = mapOf("external_source" to "imdb_id"),
        )
        if (body == null && effectiveKey != DEFAULT_TMDB_API_KEY) {
            body = fetch<TmdbFindResponse>(
                endpoint = "find/$imdbId",
                apiKey = DEFAULT_TMDB_API_KEY,
                query = mapOf("external_source" to "imdb_id"),
            )
        }
        if (body == null) return null

        val resultId = selectTmdbExternalId(
            mediaType = normalizedType,
            movieIds = body.movieResults.map { it.id },
            tvIds = body.tvResults.map { it.id },
        )?.toString()

        if (resultId != null) {
            cacheMutex.withLock {
                imdbToTmdbCache[cacheKey] = resultId
                tmdbToImdbCache["$resultId:$normalizedType"] = imdbId
            }
        } else {
            log.d { "No TMDB ID found for $imdbId ($normalizedType)" }
        }

        return resultId
    }

    private suspend inline fun <reified T> fetch(
        endpoint: String,
        apiKey: String,
        query: Map<String, String> = emptyMap(),
    ): T? {
        val url = buildTmdbUrl(endpoint = endpoint, apiKey = apiKey, query = query)
        return runCatching {
            json.decodeFromString<T>(httpGetText(url))
        }.onFailure { error ->
            log.w { "TMDB request failed for $endpoint: ${error.message}" }
        }.getOrNull()
    }

    internal fun normalizeMediaType(mediaType: String): String =
        when (mediaType.trim().lowercase()) {
            "movie", "film" -> "movie"
            "tv", "series", "show", "tvshow" -> "tv"
            else -> mediaType.trim().lowercase()
        }
}

/** Select an external-ID match without changing the requested media category. */
internal fun selectTmdbExternalId(mediaType: String, movieIds: List<Int>, tvIds: List<Int>): Int? {
    // TMDb IDs are scoped to a media type. An ID from the opposite list must not
    // be sent to a provider with the originally requested movie/TV type.
    val candidates = when (TmdbService.normalizeMediaType(mediaType)) {
        "movie" -> movieIds
        "tv" -> tvIds
        else -> movieIds + tvIds
    }
    return candidates.firstOrNull { it > 0 }
}

/** Keep the ID while removing known namespaces and any episode suffix. */
internal fun normalizeTmdbLookupId(value: String): String =
    value.trim()
        .replaceFirst(Regex("^(?:tmdb|imdb|movie|series)[:/]", RegexOption.IGNORE_CASE), "")
        .substringBefore(':')
        .substringBefore('/')
        .trim()

internal fun buildTmdbUrl(
    endpoint: String,
    apiKey: String,
    query: Map<String, String> = emptyMap(),
): String {
    val params = linkedMapOf("api_key" to apiKey)
    query.forEach { (key, value) ->
        if (value.isNotBlank()) {
            params[key] = value
        }
    }
    return buildString {
        append("https://api.themoviedb.org/3/")
        append(endpoint.removePrefix("/"))
        if (params.isNotEmpty()) {
            append("?")
            append(params.entries.joinToString("&") { (key, value) -> "$key=$value" })
        }
    }
}

@Serializable
private data class TmdbFindResponse(
    @SerialName("movie_results") val movieResults: List<TmdbExternalResult> = emptyList(),
    @SerialName("tv_results") val tvResults: List<TmdbExternalResult> = emptyList(),
)

@Serializable
private data class TmdbExternalResult(
    val id: Int,
)

@Serializable
private data class TmdbExternalIdsResponse(
    @SerialName("imdb_id") val imdbId: String? = null,
)
