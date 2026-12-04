package com.nuvio.app.features.updater

import com.nuvio.app.features.addons.httpRequestRaw
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.SerialName
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.updates_github_api_error
import org.jetbrains.compose.resources.getString

@Serializable
internal data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String? = null,
    val name: String? = null,
    val body: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    @SerialName("html_url") val htmlUrl: String? = null,
    val assets: List<GitHubAssetDto> = emptyList(),
)

@Serializable
internal data class GitHubAssetDto(
    val name: String,
    @SerialName("browser_download_url") val browserDownloadUrl: String,
    val size: Long? = null,
    @SerialName("content_type") val contentType: String? = null,
)

internal class NoChannelReleaseException : IllegalStateException()

internal data class AppUpdateAssetCandidate(
    val name: String,
    val downloadUrl: String,
    val size: Long? = null,
    val contentType: String? = null,
)

internal fun selectBestUpdateAsset(
    assets: List<AppUpdateAssetCandidate>,
    selector: AppUpdateAssetSelector,
): AppUpdateAssetCandidate? {
    val updateAssets = assets.filter { asset ->
        selector.fileExtensions.any { extension -> asset.name.endsWith(extension, ignoreCase = true) } ||
            selector.contentTypes.any { it.equals(asset.contentType, ignoreCase = true) }
    }.filter { asset ->
        selector.excludedNameFragments.none { asset.name.contains(it, ignoreCase = true) } &&
            (selector.requiredNameFragments.isEmpty() ||
                selector.requiredNameFragments.any { asset.name.contains(it, ignoreCase = true) })
    }
    if (updateAssets.isEmpty()) return null
    if (updateAssets.size == 1) return updateAssets.first()

    for (fragment in selector.preferredNameFragments) {
        updateAssets.firstOrNull { it.name.contains(fragment, ignoreCase = true) }?.let { return it }
    }
    return updateAssets.firstOrNull { asset ->
        selector.fallbackNameFragments.any { asset.name.contains(it, ignoreCase = true) }
    } ?: updateAssets.first()
}

internal object AppUpdaterRepository {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun getLatestChannelUpdate(channel: UpdateChannel): Result<AppUpdate> = runCatching {
        val source = AppUpdaterPlatform.releaseSource
        var primaryUrl = "https://api.github.com/repos/${source.owner}/${source.repo}/${releasePath(channel)}"
        var response = httpRequestRaw(
            method = "GET",
            url = primaryUrl,
            headers = mapOf(
                "Accept" to "application/vnd.github+json",
                "User-Agent" to source.userAgent,
            ),
            body = "",
        )
        currentCoroutineContext().ensureActive()
        if (response.status == 404 && primaryUrl.contains("releases/latest")) {
            // If latest returned 404 (common when only prereleases exist), fall back to list of releases
            val fallbackUrl = "https://api.github.com/repos/${source.owner}/${source.repo}/releases?per_page=20"
            response = httpRequestRaw(
                method = "GET",
                url = fallbackUrl,
                headers = mapOf(
                    "Accept" to "application/vnd.github+json",
                    "User-Agent" to source.userAgent,
                ),
                body = "",
            )
            currentCoroutineContext().ensureActive()
        }
        if (response.status == 404) throw NoChannelReleaseException()
        var responseBody = response.body
        if (response.status !in 200..299) {
            // The API allows 60 anonymous calls an hour per connection (shared by everyone on the
            // same network): past that it answers 403/429. The release pages on github.com have no
            // such limit, so read the latest release from there instead.
            responseBody = latestReleaseFromWebsite(source.owner, source.repo, source.userAgent)
                ?: error(getString(Res.string.updates_github_api_error, response.status))
        }
        selectUpdate(
            responseBody = responseBody,
            channel = channel,
            supportedAbis = AppUpdaterPlatform.getSupportedAbis(),
            selector = AppUpdaterPlatform.assetSelector,
        )
            ?: throw NoChannelReleaseException()
    }

    /** Latest release as API-shaped JSON, read from the github.com pages (no rate limit). */
    private suspend fun latestReleaseFromWebsite(owner: String, repo: String, userAgent: String): String? =
        runCatching {
            val headers = mapOf("User-Agent" to userAgent, "Accept" to "text/html")
            val latest = httpRequestRaw(
                method = "GET",
                url = "https://github.com/$owner/$repo/releases/latest",
                headers = headers,
                body = "",
            )
            val tag = latest.url.substringAfter("/releases/tag/", "").substringBefore('?').substringBefore('#')
                .takeIf { it.isNotBlank() } ?: return@runCatching null
            currentCoroutineContext().ensureActive()
            val assetsPage = httpRequestRaw(
                method = "GET",
                url = "https://github.com/$owner/$repo/releases/expanded_assets/$tag",
                headers = headers,
                body = "",
            )
            if (assetsPage.status !in 200..299) return@runCatching null
            val assets = releaseAssetsFromWebsite(assetsPage.body, owner, repo, tag)
            if (assets.isEmpty()) return@runCatching null
            json.encodeToString(
                ListSerializer(GitHubReleaseDto.serializer()),
                listOf(
                    GitHubReleaseDto(
                        tagName = tag,
                        name = tag,
                        htmlUrl = "https://github.com/$owner/$repo/releases/tag/$tag",
                        assets = assets,
                    ),
                ),
            )
        }.getOrNull()

    internal fun releaseAssetsFromWebsite(html: String, owner: String, repo: String, tag: String): List<GitHubAssetDto> {
        val prefix = "/$owner/$repo/releases/download/$tag/"
        return Regex("""href="(${Regex.escape(prefix)}[^"]+)"""").findAll(html)
            .map { it.groupValues[1] }
            .distinct()
            .map { path ->
                val name = path.removePrefix(prefix)
                GitHubAssetDto(
                    name = name,
                    browserDownloadUrl = "https://github.com$path",
                    contentType = if (name.endsWith(".apk", ignoreCase = true)) {
                        "application/vnd.android.package-archive"
                    } else null,
                )
            }
            .toList()
    }

    internal fun releasePath(channel: UpdateChannel): String = when {
        AppUpdaterPlatform.releaseSource.includePrereleases -> "releases?per_page=20"
        channel == UpdateChannel.STABLE -> "releases/latest"
        channel == UpdateChannel.BETA -> "releases?per_page=100"
        else -> "releases?per_page=20"
    }

    internal fun selectUpdate(
        responseBody: String,
        channel: UpdateChannel,
        supportedAbis: List<String>,
        selector: AppUpdateAssetSelector = AppUpdateAssetSelector(
            fileExtensions = listOf(".apk"),
            contentTypes = listOf("application/vnd.android.package-archive"),
            preferredNameFragments = supportedAbis,
            fallbackNameFragments = listOf("universal", "all"),
        ),
    ): AppUpdate? {
        val releases = try {
            json.decodeFromString<List<GitHubReleaseDto>>(responseBody)
        } catch (_: Exception) {
            try {
                listOf(json.decodeFromString<GitHubReleaseDto>(responseBody))
            } catch (_: Exception) {
                emptyList()
            }
        }
        val eligibleReleases = ReleaseSelector.eligibleReleases(releases, channel)
        val releasesToCheck = if (channel == UpdateChannel.ALL_RELEASES) {
            eligibleReleases.take(1)
        } else {
            eligibleReleases
        }
        return releasesToCheck.firstNotNullOfOrNull { release ->
            val asset = selectBestUpdateAsset(
                assets = release.assets.map { candidate ->
                    AppUpdateAssetCandidate(
                        name = candidate.name,
                        downloadUrl = candidate.browserDownloadUrl,
                        size = candidate.size,
                        contentType = candidate.contentType,
                    )
                },
                selector = selector,
            ) ?: return@firstNotNullOfOrNull null
            val tag = if (channel == UpdateChannel.ALL_RELEASES) {
                release.tagName?.takeIf(String::isNotBlank)
                    ?: release.name?.takeIf(String::isNotBlank)
                    ?: return@firstNotNullOfOrNull null
            } else {
                release.tagName?.takeIf { VersionUtils.parse(it) != null }
                    ?: release.name.orEmpty()
            }
            AppUpdate(
                tag = tag,
                title = release.name?.takeIf { it.isNotBlank() } ?: tag,
                notes = release.body.orEmpty(),
                releaseUrl = release.htmlUrl,
                assetName = asset.name,
                assetUrl = asset.downloadUrl,
                assetSizeBytes = asset.size,
            )
        }
    }
}
