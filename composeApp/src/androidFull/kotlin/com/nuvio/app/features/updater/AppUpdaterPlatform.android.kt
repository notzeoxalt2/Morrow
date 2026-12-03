package com.nuvio.app.features.updater

import com.nuvio.app.core.build.AppVersionConfig

actual object AppUpdaterPlatform {
    actual val isSupported: Boolean = true
    actual val isDebugBuild: Boolean
        get() = AndroidAppUpdaterPlatform.isDebugBuild()
    actual val hasSingleUpdateChannel: Boolean = false

    actual val releaseSource: AppUpdateReleaseSource = AppUpdateReleaseSource(
        owner = "notzeoxalt2",
        repo = "MorrowMobile",
        channelBranch = null,
        userAgent = "MorrowMobile",
    )

    actual val assetSelector: AppUpdateAssetSelector
        get() = AppUpdateAssetSelector(
            fileExtensions = listOf(".apk"),
            contentTypes = listOf("application/vnd.android.package-archive"),
            preferredNameFragments = AndroidAppUpdaterPlatform.getSupportedAbis(),
            fallbackNameFragments = listOf("universal", "all"),
            // Phone and TV are separate APKs in the same release: "...-tv-..." assets are TV builds.
            // Same release carries phone, TV ("-tv-") and Low End ("-lowend-") APKs; each build only takes its own.
            excludedNameFragments = when (AndroidAppUpdaterPlatform.deviceMode()) {
                "tv", "lowend" -> emptyList()
                else -> listOf("-tv-", "-tv.", "_tv_", "-lowend-", "-lowend.")
            },
            requiredNameFragments = when (AndroidAppUpdaterPlatform.deviceMode()) {
                "tv" -> listOf("-tv-", "-tv.", "_tv_")
                "lowend" -> listOf("-lowend-", "-lowend.")
                else -> emptyList()
            },
        )

    actual val currentVersionName: String = AppVersionConfig.VERSION_NAME

    actual fun getSupportedAbis(): List<String> = AndroidAppUpdaterPlatform.getSupportedAbis()

    actual fun getIgnoredTag(): String? = AndroidAppUpdaterPlatform.getIgnoredTag()

    actual fun setIgnoredTag(tag: String?) {
        AndroidAppUpdaterPlatform.setIgnoredTag(tag)
    }

    actual fun getUpdateChannel(): String? = AndroidAppUpdaterPlatform.getUpdateChannel()

    actual fun setUpdateChannel(channel: String) {
        AndroidAppUpdaterPlatform.setUpdateChannel(channel)
    }

    actual fun deleteDownloadedUpdate(path: String) {
        AndroidAppUpdaterPlatform.deleteDownloadedUpdate(path)
    }

    actual suspend fun downloadUpdateAsset(
        assetUrl: String,
        assetName: String,
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit,
    ): Result<String> = AndroidAppUpdaterPlatform.downloadUpdateAsset(assetUrl, assetName, onProgress)

    actual fun canInstallDownloadedUpdate(): Boolean = AndroidAppUpdaterPlatform.canRequestPackageInstalls()

    actual fun openInstallPermissionSettings() {
        AndroidAppUpdaterPlatform.openUnknownSourcesSettings()
    }

    actual fun installDownloadedUpdate(path: String): Result<Unit> = AndroidAppUpdaterPlatform.installDownloadedUpdate(path)
}
