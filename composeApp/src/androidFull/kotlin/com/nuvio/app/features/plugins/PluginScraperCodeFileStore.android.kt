package com.nuvio.app.features.plugins

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import java.io.File
import java.util.concurrent.ConcurrentHashMap

internal class PluginScraperCodeFileStore(
    private val root: File,
) {
    private val locksByFile = ConcurrentHashMap<String, SynchronizedObject>()

    fun contains(profileId: Int, scraperId: String): Boolean {
        val file = scraperCodeFile(profileId, scraperId)
        return synchronized(lockFor(file)) { file.isFile }
    }

    fun load(profileId: Int, scraperId: String): String? {
        val file = scraperCodeFile(profileId, scraperId)
        return synchronized(lockFor(file)) {
            if (!file.isFile) return@synchronized null
            runCatching { file.readText() }.getOrNull()
        }
    }

    fun save(
        profileId: Int,
        scraperId: String,
        code: String,
        overwrite: Boolean,
    ): Boolean {
        val target = scraperCodeFile(profileId, scraperId)
        return synchronized(lockFor(target)) {
            if (!overwrite && target.isFile) return@synchronized true
            val directory = target.parentFile ?: return@synchronized false
            if (!directory.isDirectory && !directory.mkdirs() && !directory.isDirectory) {
                return@synchronized false
            }

            val temporary = runCatching {
                File.createTempFile("scraper-", ".tmp", directory)
            }.getOrNull() ?: return@synchronized false
            val backup = directory.resolve("${target.name}.backup")

            try {
                temporary.bufferedWriter().use { writer -> writer.write(code) }
                if (!overwrite && target.isFile) return@synchronized true
                if (backup.exists() && !backup.delete()) return@synchronized false
                val hadTarget = target.exists()
                if (hadTarget && !target.renameTo(backup)) return@synchronized false
                if (!temporary.renameTo(target)) {
                    if (hadTarget) backup.renameTo(target)
                    return@synchronized false
                }
                if (backup.exists()) backup.delete()
                true
            } catch (_: Throwable) {
                false
            } finally {
                if (temporary.exists()) temporary.delete()
                if (backup.exists() && !target.exists()) backup.renameTo(target)
            }
        }
    }

    private fun scraperCodeFile(profileId: Int, scraperId: String): File {
        val fileName = "${pluginDigestHex("SHA256", scraperId)}.js"
        return root.resolve(profileId.toString()).resolve(fileName)
    }

    private fun lockFor(file: File): SynchronizedObject =
        locksByFile.computeIfAbsent(file.absolutePath) { SynchronizedObject() }
}
