package com.nuvio.app.features.plugins

import java.io.RandomAccessFile
import java.io.StringReader
import java.io.StringWriter
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.Properties

/**
 * File-backed desktop plugin data. The old single Properties file can contain many megabytes
 * of scraper source. Loading or changing one setting through Properties would parse and rewrite
 * every script, so legacy values are indexed once and copied into small, independent files as
 * they are used.
 */
internal class DesktopPluginDataStore(
    private val root: Path,
    private val legacyFile: Path = root.resolve("morrow_plugins.properties"),
) {
    private val lock = Any()

    private val legacyOffsets: Map<String, Long> by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        buildLegacyOffsetIndex()
    }

    fun loadState(profileId: Int): String? = loadOrMigrate(
        stateFile(profileId),
        "plugins_state_$profileId",
    )

    fun saveState(profileId: Int, payload: String) = writeAtomically(stateFile(profileId), payload)

    fun hasScraperCode(profileId: Int, scraperId: String): Boolean = synchronized(lock) {
        val file = scraperCodeFile(profileId, scraperId)
        Files.exists(file) || legacyOffset(scraperCodeKey(profileId, scraperId)) != null
    }

    fun loadScraperCode(profileId: Int, scraperId: String): String? = loadOrMigrate(
        scraperCodeFile(profileId, scraperId),
        scraperCodeKey(profileId, scraperId),
    )

    fun saveScraperCode(
        profileId: Int,
        scraperId: String,
        code: String,
        overwrite: Boolean,
    ): Boolean = synchronized(lock) {
        val file = scraperCodeFile(profileId, scraperId)
        if (!overwrite && (Files.exists(file) || legacyOffset(scraperCodeKey(profileId, scraperId)) != null)) {
            return@synchronized true
        }
        runCatching { writeAtomically(file, code) }.isSuccess
    }

    fun loadScraperSettings(scraperId: String): String? = loadOrMigrate(
        settingsFile(scraperId),
        "settings_$scraperId",
    )

    fun saveScraperSettings(scraperId: String, payload: String) =
        writeAtomically(settingsFile(scraperId), payload)

    private fun loadOrMigrate(file: Path, legacyKey: String): String? = synchronized(lock) {
        if (Files.exists(file)) return@synchronized Files.readString(file, StandardCharsets.UTF_8)
        val legacy = readLegacyValue(legacyKey) ?: return@synchronized null
        writeAtomically(file, legacy)
        legacy
    }

    private fun readLegacyValue(key: String): String? {
        val offset = legacyOffset(key) ?: return null
        return runCatching {
            RandomAccessFile(legacyFile.toFile(), "r").use { input ->
                input.seek(offset)
                val propertyLine = input.readLine() ?: return@use null
                Properties().apply { load(StringReader(propertyLine)) }.getProperty(key)
            }
        }.getOrNull()
    }

    private fun legacyOffset(key: String): Long? = legacyOffsets[encodePropertyKey(key)]

    private fun buildLegacyOffsetIndex(): Map<String, Long> = runCatching {
        if (!Files.isRegularFile(legacyFile)) return@runCatching emptyMap()
        buildMap {
            RandomAccessFile(legacyFile.toFile(), "r").use { input ->
                while (true) {
                    val offset = input.filePointer
                    val line = input.readLine() ?: break
                    if (line.isEmpty() || line[0] == '#' || line[0] == '!') continue
                    val separator = propertySeparator(line)
                    if (separator > 0) put(line.substring(0, separator), offset)
                }
            }
        }
    }.getOrDefault(emptyMap())

    private fun writeAtomically(file: Path, value: String) = synchronized(lock) {
        Files.createDirectories(file.parent)
        val temporary = Files.createTempFile(file.parent, "${file.fileName}.", ".tmp")
        try {
            Files.writeString(temporary, value, StandardCharsets.UTF_8)
            try {
                Files.move(
                    temporary,
                    file,
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

    private fun stateFile(profileId: Int): Path =
        root.resolve("plugin-data").resolve("state").resolve("$profileId.json")

    private fun scraperCodeFile(profileId: Int, scraperId: String): Path =
        root.resolve("plugin-data")
            .resolve("scrapers")
            .resolve("profile-$profileId")
            .resolve("${pluginDigestHex("SHA256", scraperId)}.js")

    private fun settingsFile(scraperId: String): Path =
        root.resolve("plugin-data")
            .resolve("settings")
            .resolve("${pluginDigestHex("SHA256", scraperId)}.json")

    private fun scraperCodeKey(profileId: Int, scraperId: String): String =
        "scraper_code_${profileId}_${pluginDigestHex("SHA256", scraperId)}"

    private fun encodePropertyKey(key: String): String {
        val writer = StringWriter()
        Properties().apply { setProperty(key, "") }.store(writer, null)
        val line = writer.toString().lineSequence().first { it.isNotEmpty() && it[0] != '#' && it[0] != '!' }
        return line.substring(0, propertySeparator(line))
    }

    private fun propertySeparator(line: String): Int {
        var escaped = false
        line.forEachIndexed { index, char ->
            if (escaped) {
                escaped = false
            } else {
                when {
                    char == '\\' -> escaped = true
                    char == '=' || char == ':' || char == ' ' || char == '\t' || char == '\u000c' ->
                        return index
                }
            }
        }
        return line.length
    }
}
