package com.nuvio.app.features.plugins

import nuvio.composeapp.generated.resources.Res
import org.jetbrains.compose.resources.ExperimentalResourceApi

/**
 * A copy of the two default Morrow provider repositories ships inside the app
 * (composeResources/files/bundled-providers). On a fresh install the providers are
 * installed from it instantly, then replaced by the live GitHub versions in the
 * background. Refresh it with scratchpad/snapshot_providers.py before a release.
 */
internal object BundledProviderSnapshot {
    private val repoKeys = mapOf(
        "notzeoxalt2/morrowx1movies/main/" to "movies",
        "notzeoxalt2/morrowx1anime/main/" to "anime",
    )
    private val allowedPath = Regex("manifest\\.json|providers/[A-Za-z0-9._-]+\\.js")

    private fun resourcePath(url: String): String? {
        val clean = url.substringBefore('?').substringBefore('#')
            .replace("/refs/heads/", "/")
            .removePrefix("https://raw.githubusercontent.com/")
        val (prefix, key) = repoKeys.entries.firstOrNull { clean.startsWith(it.key) } ?: return null
        val path = clean.removePrefix(prefix)
        if (!allowedPath.matches(path)) return null
        return "files/bundled-providers/$key/$path"
    }

    fun hasSnapshot(manifestUrl: String): Boolean = resourcePath(manifestUrl) != null

    @OptIn(ExperimentalResourceApi::class)
    suspend fun text(url: String): String? {
        val path = resourcePath(url) ?: return null
        return runCatching { Res.readBytes(path).decodeToString() }.getOrNull()
    }
}
