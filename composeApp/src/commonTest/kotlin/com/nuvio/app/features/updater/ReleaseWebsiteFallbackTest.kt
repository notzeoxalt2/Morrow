package com.nuvio.app.features.updater

import kotlin.test.Test
import kotlin.test.assertEquals

class ReleaseWebsiteFallbackTest {
    @Test
    fun readsAssetLinksFromTheExpandedAssetsPage() {
        val html = """
            <a href="/me/Morrow/releases/download/v1.1.55/Morrow-Windows-x64-1.1.55.msi" rel="nofollow">
            <a href="/me/Morrow/releases/download/v1.1.55/Morrow-Windows-x64-1.1.55.msi" rel="nofollow">
            <a href="/me/Morrow/archive/refs/tags/v1.1.55.zip" rel="nofollow">
            <a href="/me/Morrow/releases/download/v1.1.55/Morrow-Android-phone-arm64-v8a-0.4.41.apk">
        """.trimIndent()

        val assets = AppUpdaterRepository.releaseAssetsFromWebsite(html, "me", "Morrow", "v1.1.55")

        assertEquals(
            listOf("Morrow-Windows-x64-1.1.55.msi", "Morrow-Android-phone-arm64-v8a-0.4.41.apk"),
            assets.map { it.name },
        )
        assertEquals(
            "https://github.com/me/Morrow/releases/download/v1.1.55/Morrow-Windows-x64-1.1.55.msi",
            assets.first().browserDownloadUrl,
        )
        assertEquals("application/vnd.android.package-archive", assets.last().contentType)
    }
}
