package com.nuvio.app.features.downloads

import android.util.AtomicFile
import java.io.File
import java.net.URI
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

internal actual class DownloadSubtitleStorage actual constructor(localVideoUri: String) {
    private val directory = File(File(URI(localVideoUri)).path + ".subtitles")

    actual fun read(fileName: String): String? {
        val target = file(fileName)
        if (fileName == "manifest.json") {
            val pendingManifest = File("${target.path}.new").takeIf(File::isFile)
                ?.let { pending -> runCatching { pending.readText() }.getOrNull() }
                ?.takeIf { text ->
                    runCatching {
                        Json.parseToJsonElement(text).jsonObject["tracks"]?.jsonArray != null
                    }.getOrDefault(false)
                }
            if (pendingManifest != null) return pendingManifest
        }
        return runCatching { AtomicFile(target).readFully().decodeToString() }.getOrNull()
    }

    actual fun write(fileName: String, text: String) {
        check(directory.isDirectory || directory.mkdirs()) { "Cannot create subtitle directory" }
        val file = AtomicFile(file(fileName))
        val output = file.startWrite()
        try {
            output.write(text.toByteArray(Charsets.UTF_8))
            file.finishWrite(output)
        } catch (error: Throwable) {
            file.failWrite(output)
            throw error
        }
    }

    actual fun localFileUri(fileName: String): String? =
        file(fileName).takeIf { it.isFile }?.toURI()?.toString()

    actual fun remove() {
        directory.deleteRecursively()
    }

    private fun file(fileName: String): File {
        require(fileName.isNotBlank() && File(fileName).name == fileName && fileName != "." && fileName != "..")
        return File(directory, fileName)
    }
}
