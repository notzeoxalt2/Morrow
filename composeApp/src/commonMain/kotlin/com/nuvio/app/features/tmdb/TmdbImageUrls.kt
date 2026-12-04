package com.nuvio.app.features.tmdb

private const val TMDB_W1280_IMAGE_PREFIX = "https://image.tmdb.org/t/p/w1280/"
private const val TMDB_W780_IMAGE_PREFIX = "https://image.tmdb.org/t/p/w780/"
private const val TMDB_ORIGINAL_IMAGE_PREFIX = "https://image.tmdb.org/t/p/original/"

internal fun originalTmdbImageUrl(imageUrl: String?): String? {
    if (imageUrl == null) return null
    // Full-size banners on big screens, whatever size the addon handed us.
    TMDB_SIZED_IMAGE.find(imageUrl)?.let { match ->
        return TMDB_ORIGINAL_IMAGE_PREFIX + imageUrl.substring(match.range.last + 1)
    }
    METAHUB_SIZED_BACKGROUND.find(imageUrl)?.let { match ->
        // "large" is the same textless banner in 4K; MetaHub's "original" is often a different
        // poster-style image with the title baked in, which clashed with the logo on top.
        return imageUrl.replaceRange(match.range, "/background/large/")
    }
    return imageUrl
}

private val TMDB_SIZED_IMAGE = Regex("""^https?://image\.tmdb\.org/t/p/w\d+/""")
private val METAHUB_SIZED_BACKGROUND = Regex("""/background/(?:small|medium|original)/""")

/** Use a backdrop size suited to a phone viewport instead of downloading a desktop-sized image. */
internal fun mobileTmdbBackdropUrl(imageUrl: String?): String? {
    if (imageUrl == null || !imageUrl.startsWith(TMDB_W1280_IMAGE_PREFIX)) return imageUrl
    return TMDB_W780_IMAGE_PREFIX + imageUrl.removePrefix(TMDB_W1280_IMAGE_PREFIX)
}
