package com.nuvio.app.features.player.skip

import com.nuvio.app.features.addons.httpGetText
import com.nuvio.app.features.addons.httpPostJsonWithHeaders
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json

internal object SkipIntroApi {

    private const val REQUEST_TIMEOUT_MS = 4_000L
    private const val INTRODB_BASE_URL = "https://api.introdb.app"

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private const val ANISKIP_BASE = "https://api.aniskip.com/v2/"
    private const val ANIMESKIP_BASE = "https://api.anime-skip.com/"

    // --- IntroDb ---

    suspend fun getIntroDbSegments(
        imdbId: String,
        season: Int? = null,
        episode: Int? = null,
        isMovie: Boolean = false,
    ): IntroDbSegmentsResponse? {
        val query = if (isMovie) {
            "imdb_id=$imdbId&is_movie=true"
        } else {
            val seasonNumber = season?.takeIf { it > 0 } ?: return null
            val episodeNumber = episode?.takeIf { it > 0 } ?: return null
            "imdb_id=$imdbId&season=$seasonNumber&episode=$episodeNumber"
        }
        val url = "$INTRODB_BASE_URL/segments?$query"
        return withTimeoutOrNull(REQUEST_TIMEOUT_MS) {
            try {
                val text = httpGetText(url, timeoutMillis = REQUEST_TIMEOUT_MS)
                json.decodeFromString<IntroDbSegmentsResponse>(text)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            }
        }
    }

    suspend fun submitIntro(
        apiKey: String,
        request: SubmitIntroRequest,
    ): Boolean {
        if (apiKey.isBlank()) return false
        val url = "$INTRODB_BASE_URL/submit"
        val body = json.encodeToString(SubmitIntroRequest.serializer(), request)
        val headers = mapOf(
            "X-API-Key" to apiKey,
            "Content-Type" to "application/json"
        )
        return withTimeoutOrNull(REQUEST_TIMEOUT_MS) {
            try {
                val response = com.nuvio.app.features.addons.httpRequestRaw(
                    method = "POST",
                    url = url,
                    headers = headers,
                    body = body
                )
                response.status == 200 || response.status == 201
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                false
            }
        } ?: false
    }

    suspend fun verifyIntroDbApiKey(apiKey: String): Boolean {
        if (apiKey.isBlank()) return false
        val url = "$INTRODB_BASE_URL/submit"
        val headers = mapOf(
            "X-API-Key" to apiKey,
            "Content-Type" to "application/json"
        )
        return withTimeoutOrNull(REQUEST_TIMEOUT_MS) {
            try {
                val response = com.nuvio.app.features.addons.httpRequestRaw(
                    method = "POST",
                    url = url,
                    headers = headers,
                    body = "{}"
                )

                // 400 means auth passed but the empty payload was rejected.
                response.status == 400 || response.status == 200 || response.status == 201
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                false
            }
        } ?: false
    }

    // --- AniSkip ---

    suspend fun getAniSkipTimes(
        malId: String,
        episode: Int,
    ): AniSkipResponse? {
        val types = "types=op&types=ed&types=recap&types=mixed-op&types=mixed-ed"
        val url = "${ANISKIP_BASE}skip-times/$malId/$episode?$types&episodeLength=0"
        return withTimeoutOrNull(REQUEST_TIMEOUT_MS) {
            try {
                val text = httpGetText(url, timeoutMillis = REQUEST_TIMEOUT_MS)
                json.decodeFromString<AniSkipResponse>(text)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            }
        }
    }

    // --- Anime-Skip GraphQL ---

    suspend fun queryAnimeSkip(clientId: String, graphqlQuery: String): AnimeSkipGraphqlResponse? {
        val body = json.encodeToString(
            kotlinx.serialization.json.JsonObject.serializer(),
            kotlinx.serialization.json.buildJsonObject {
                put("query", kotlinx.serialization.json.JsonPrimitive(graphqlQuery))
            }
        )
        val headers = mapOf(
            "X-Client-ID" to clientId,
            "Content-Type" to "application/json",
        )
        return withTimeoutOrNull(REQUEST_TIMEOUT_MS) {
            try {
                val text = httpPostJsonWithHeaders(ANIMESKIP_BASE + "graphql", body, headers)
                json.decodeFromString<AnimeSkipGraphqlResponse>(text)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            }
        }
    }
}
