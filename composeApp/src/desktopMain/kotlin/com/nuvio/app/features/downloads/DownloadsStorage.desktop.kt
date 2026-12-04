package com.nuvio.app.features.downloads

import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.core.storage.ProfileScopedKey

internal actual object DownloadsStorage {
    private val store = DesktopStorage.store("nuvio_downloads")

    actual fun loadPayload(): String? {
        DownloadsPlatformDownloader.scheduleOrphanSweep(::loadAllProfilePayloads)
        return store.getString(ProfileScopedKey.of("downloads"))
    }

    /** Saved download lists of every profile; the downloads folder is shared by all of them. */
    private fun loadAllProfilePayloads(): List<String> =
        store.keys().filter { it.startsWith("downloads_") }.mapNotNull(store::getString)

    actual fun savePayload(payload: String) {
        store.putString(ProfileScopedKey.of("downloads"), payload)
    }
}
