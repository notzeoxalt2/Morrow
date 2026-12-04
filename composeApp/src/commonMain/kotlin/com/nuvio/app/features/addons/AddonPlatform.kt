package com.nuvio.app.features.addons

internal expect object AddonStorage {
    fun hasInstalledAddonUrls(profileId: Int): Boolean
    fun loadInstalledAddonUrls(profileId: Int): List<String>
    fun saveInstalledAddonUrls(profileId: Int, urls: List<String>)
    fun loadAddonEnabledStates(profileId: Int): Map<String, Boolean>
    fun saveAddonEnabledStates(profileId: Int, states: Map<String, Boolean>)
}

data class RawHttpResponse(
    val status: Int,
    val statusText: String,
    val url: String,
    val body: String,
    val headers: Map<String, String>,
    val bodyBase64: String? = null,
)

/** Default safety limit for generic and plugin-provided HTTP responses. */
internal const val DefaultRawHttpResponseMaxBytes = 1024 * 1024

/**
 * Providers check video links with plain GETs. Hosts that ignore Range (Google's 10Gbps files,
 * many workers) then send the whole file, and reading up to 8 MB of video per check pulled
 * ~220 MB for one title, filling the connection and slowing every other provider. A link check
 * only needs the status, headers and the first bytes, so media bodies stop early. Playlists
 * (m3u8/mpd) are text and come through whole.
 */
internal fun rawBodyByteCap(contentType: String?, requested: Int): Int {
    val type = contentType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
    if (type.isEmpty() || "mpegurl" in type || "dash+xml" in type) return requested
    val cap = when {
        type.startsWith("video/") || type.startsWith("audio/") || type.startsWith("image/") -> 64 * 1024
        type == "application/octet-stream" || type == "binary/octet-stream" ||
            type == "application/x-matroska" || type == "application/mp4" -> 256 * 1024
        else -> return requested
    }
    return minOf(requested, cap)
}

expect suspend fun httpGetText(url: String, timeoutMillis: Long? = null): String

expect suspend fun httpPostJson(url: String, body: String): String

expect suspend fun httpGetTextWithHeaders(
    url: String,
    headers: Map<String, String>,
    timeoutMillis: Long? = null,
): String

expect suspend fun httpPostJsonWithHeaders(
    url: String,
    body: String,
    headers: Map<String, String>,
): String

expect suspend fun httpRequestRaw(
    method: String,
    url: String,
    headers: Map<String, String>,
    body: String,
    followRedirects: Boolean = true,
    maxResponseBodyBytes: Int = DefaultRawHttpResponseMaxBytes,
): RawHttpResponse
