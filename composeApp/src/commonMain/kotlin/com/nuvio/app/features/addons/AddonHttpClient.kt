package com.nuvio.app.features.addons

internal suspend fun fetchAddonResponseText(
    url: String,
    forceRefresh: Boolean = false,
    timeoutMillis: Long? = null,
): String =
    if (forceRefresh) {
        httpGetTextWithHeaders(
            url = url,
            headers = mapOf("Cache-Control" to "no-cache"),
            timeoutMillis = timeoutMillis,
        )
    } else {
        httpGetText(url, timeoutMillis)
    }
