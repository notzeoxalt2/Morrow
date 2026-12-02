package com.nuvio.app.features.plugins

import com.nuvio.app.core.storage.DesktopStorage
import java.util.Locale

internal object PluginStorage {
    private val store by lazy { DesktopPluginDataStore(DesktopStorage.rootDir) }

    fun loadState(profileId: Int): String? = store.loadState(profileId)

    fun saveState(profileId: Int, payload: String) {
        store.saveState(profileId, payload)
    }

    fun hasScraperCode(profileId: Int, scraperId: String): Boolean =
        store.hasScraperCode(profileId, scraperId)

    fun loadScraperCode(profileId: Int, scraperId: String): String? =
        store.loadScraperCode(profileId, scraperId)

    fun saveScraperCode(
        profileId: Int,
        scraperId: String,
        code: String,
        overwrite: Boolean,
    ): Boolean = store.saveScraperCode(profileId, scraperId, code, overwrite)

    fun loadScraperSettings(scraperId: String): String? =
        store.loadScraperSettings(scraperId)

    fun saveScraperSettings(scraperId: String, payload: String) {
        store.saveScraperSettings(scraperId, payload)
    }
}

internal fun currentPluginPlatform(): String = "desktop"

internal fun currentPluginPlatformTags(): Set<String> {
    val osName = System.getProperty("os.name").orEmpty().lowercase(Locale.ROOT)
    val osTag = when {
        osName.contains("mac") || osName.contains("darwin") -> "macos"
        osName.contains("win") -> "windows"
        osName.contains("linux") -> "linux"
        else -> null
    }
    return buildSet {
        add(currentPluginPlatform())
        add("jvm")
        osTag?.let(::add)
    }
}

internal fun currentEpochMillis(): Long = System.currentTimeMillis()

internal fun bundledPluginPreviewText(url: String): String? {
    if (!DesktopStorage.isProviderPreview) return null
    val path = bundledAnimePreviewPath(url) ?: return null
    return PluginStorage.javaClass.classLoader.getResourceAsStream("morrow-provider-preview/$path")
        ?.bufferedReader()?.use { it.readText() }
}
