package com.nuvio.app.features.streams

import com.nuvio.app.features.addons.ManagedAddon
import com.nuvio.app.features.plugins.PluginScraper

/**
 * Cache streams only for the profile and source configuration that produced them.
 * Profiles can have different provider lists, and add-on/plugin refreshes may change
 * the actual route contract without changing the title/episode cache key.
 */
internal fun streamSourceCacheScope(
    profileId: Int,
    addons: List<ManagedAddon>,
    scrapers: List<PluginScraper>,
): String {
    val addonContracts = addons.asSequence()
        .filter { it.enabled }
        .map { addon ->
            val manifest = addon.manifest
            val streamResources = manifest?.resources.orEmpty()
                .filter { it.name.equals("stream", ignoreCase = true) }
                .map { resource ->
                    listOf(
                        resource.types.map(String::lowercase).sorted().joinToString(","),
                        resource.idPrefixes.map(String::lowercase).sorted().joinToString(","),
                    ).joinToString("|")
                }
                .sorted()
                .joinToString(";")
            listOf(
                "addon",
                addon.manifestUrl.trim().trimEnd('/'),
                manifest?.id.orEmpty().lowercase(),
                manifest?.version.orEmpty(),
                manifest?.transportUrl.orEmpty(),
                manifest?.idPrefixes.orEmpty().map(String::lowercase).sorted().joinToString(","),
                manifest?.animeEpisodeNumbering.orEmpty().lowercase(),
                streamResources,
            ).joinToString("|")
        }
        .sorted()
        .toList()

    val pluginContracts = scrapers.asSequence()
        .filter { it.enabled && it.manifestEnabled }
        .map { scraper ->
            listOf(
                "plugin",
                scraper.repositoryUrl.trim().trimEnd('/'),
                scraper.id.lowercase(),
                scraper.version,
                scraper.filename,
                scraper.code.length.toString(),
                scraper.code.hashCode().toString(),
                scraper.supportedTypes.map(String::lowercase).sorted().joinToString(","),
                scraper.animeEpisodeNumbering.orEmpty().lowercase(),
            ).joinToString("|")
        }
        .sorted()
        .toList()

    return buildList {
        add("profile:$profileId")
        addAll(addonContracts)
        addAll(pluginContracts)
    }.joinToString("\u001e")
}
