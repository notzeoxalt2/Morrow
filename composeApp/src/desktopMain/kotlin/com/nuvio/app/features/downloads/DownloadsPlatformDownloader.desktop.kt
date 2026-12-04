package com.nuvio.app.features.downloads

import com.nuvio.app.core.storage.DesktopStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.awt.Desktop
import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLongArray
import kotlin.io.path.createDirectories

// HTTP/1.1 on purpose: with HTTP/2 every ranged request would be multiplexed onto one TCP
// connection, and the point of segmenting is to get several connections (CDNs and debrid
// hosts usually cap throughput per connection).
private val desktopDownloadHttpClient: HttpClient = HttpClient.newBuilder()
    .version(HttpClient.Version.HTTP_1_1)
    .connectTimeout(Duration.ofSeconds(60))
    .followRedirects(HttpClient.Redirect.NORMAL)
    .build()

/** Parallel connections used when the server supports byte ranges. */
private const val SegmentedConnections = 6

/** Below this size one connection is fast enough and segmenting is not worth the requests. */
private const val MinSegmentedBytes = 16L * 1024 * 1024

/** Files are split into at most this many chunks; workers pull chunks from a queue. */
private const val MaxChunks = 48
private const val MinChunkBytes = 8L * 1024 * 1024

private const val IoBufferBytes = 512 * 1024
private const val ProgressIntervalMs = 500L
private const val SegmentStateIntervalMs = 2_000L
private const val ChunkAttempts = 4
private const val ConnectionLimitRetries = 6
private const val SegmentStateHeader = "morrow-segments-v1"
private const val DeleteAttempts = 25
private const val DeleteRetryDelayMs = 200L
private const val OrphanSweepDelayMs = 5_000L
private const val OrphanMinAgeMs = 60_000L

/** Files a download leaves next to its destination until it completes. */
private val partialSuffixes = listOf(".part.segments.tmp", ".part.segments", ".part")

private val cleanupExecutor: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { runnable ->
    Thread(runnable, "morrow-download-cleanup").apply { isDaemon = true }
}

internal actual object DownloadsPlatformDownloader {
    /** Running download coroutine per destination file name. */
    private val activeTasks = ConcurrentHashMap<String, Job>()
    @Volatile private var orphanSweepScheduled = false

    private val downloadsDir: File
        get() = File(DesktopStorage.rootDir.resolve("downloads").also { it.createDirectories() }.toUri())

    actual fun restoreItem(item: DownloadItem): DownloadItem =
        if (item.status == DownloadStatus.Downloading) {
            item.copy(status = DownloadStatus.Paused, errorMessage = null)
        } else {
            item
        }

    actual fun start(
        request: DownloadPlatformRequest,
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit,
        onSuccess: (localFileUri: String, totalBytes: Long?) -> Unit,
        onFailure: (message: String) -> Unit,
        onPaused: () -> Unit,
    ): DownloadsTaskHandle {
        val job = SupervisorJob()
        val scope = CoroutineScope(job + Dispatchers.IO)
        val openStreams = OpenStreams()

        val fileName = request.destinationFileName
        val task = scope.launch {
            val destination = File(downloadsDir, request.destinationFileName)
            val tempFile = File(downloadsDir, "${request.destinationFileName}.part")
            val stateFile = segmentStateFile(request.destinationFileName)

            try {
                val totalBytes = runDownload(request, tempFile, stateFile, openStreams, onProgress)

                if (destination.exists()) {
                    destination.delete()
                }
                if (!tempFile.renameTo(destination)) {
                    tempFile.copyTo(destination, overwrite = true)
                    tempFile.delete()
                }
                stateFile.delete()

                val finalSize = destination.length()
                onSuccess(destination.toURI().toString(), totalBytes ?: finalSize)
            } catch (error: CancellationException) {
                onPaused()
                throw error
            } catch (error: Throwable) {
                // Pausing closes the sockets, so a read can fail with an IOException
                // instead of a CancellationException.
                if (job.isCancelled) {
                    onPaused()
                } else {
                    if (error is RangeNotHonoredException) {
                        // Start over as a single stream on the automatic retry.
                        stateFile.delete()
                        tempFile.delete()
                    }
                    onFailure(error.message ?: "Download failed")
                }
            }
        }

        activeTasks[fileName] = task
        task.invokeOnCompletion { activeTasks.remove(fileName, task) }

        return DesktopDownloadsTaskHandle(job, openStreams)
    }

    /** Downloads into [tempFile] and returns the total size, if known. */
    private suspend fun runDownload(
        request: DownloadPlatformRequest,
        tempFile: File,
        stateFile: File,
        openStreams: OpenStreams,
        onProgress: (Long, Long?) -> Unit,
    ): Long? {
        // Resume a segmented download from its saved chunk offsets.
        val savedState = if (tempFile.exists()) SegmentState.read(stateFile) else null
        if (savedState != null) {
            return downloadSegmented(request, tempFile, stateFile, savedState, openStreams, onProgress)
        }
        stateFile.delete()

        // Legacy/single-stream resume: the .part file is one contiguous prefix.
        val resumeFromBytes = tempFile.takeIf { it.exists() }?.length()?.coerceAtLeast(0L) ?: 0L
        if (resumeFromBytes > 0L) {
            var response = sendDownloadRequest(request, resumeFromBytes, null)
            if (response.statusCode() == 416) {
                response.body().close()
                tempFile.delete()
                response = sendDownloadRequest(request, null, null)
            }
            return downloadSingleStream(response, tempFile, resumeFromBytes, openStreams, onProgress)
        }

        // Fresh download: ask for the whole file as a range to learn whether ranges work.
        var probe = sendDownloadRequest(request, 0L, null)
        if (probe.statusCode() == 416) {
            probe.body().close()
            probe = sendDownloadRequest(request, null, null)
        }
        val probeRange = parseContentRange(probe.headers().firstValue("Content-Range").orElse(null))
        val canSegment = probe.statusCode() == 206 &&
            probeRange != null &&
            probeRange.start == 0L &&
            probeRange.total != null &&
            probeRange.total >= MinSegmentedBytes
        if (!canSegment) {
            return downloadSingleStream(probe, tempFile, 0L, openStreams, onProgress)
        }
        runCatching { probe.body().close() }

        val total = probeRange.total
        tempFile.delete()
        // Sparse so NTFS does not zero-fill everything up to a far segment's first write.
        FileChannel.open(
            tempFile.toPath(),
            StandardOpenOption.CREATE_NEW,
            StandardOpenOption.WRITE,
            StandardOpenOption.SPARSE,
        ).use { channel ->
            channel.write(ByteBuffer.wrap(byteArrayOf(0)), total - 1)
        }
        val state = SegmentState.create(total)
        state.write(stateFile)
        return downloadSegmented(request, tempFile, stateFile, state, openStreams, onProgress)
    }

    private suspend fun downloadSingleStream(
        response: HttpResponse<InputStream>,
        tempFile: File,
        resumeFromBytes: Long,
        openStreams: OpenStreams,
        onProgress: (Long, Long?) -> Unit,
    ): Long? = coroutineScope {
        if (response.statusCode() !in 200..299) {
            response.body().close()
            error("Download failed with HTTP ${response.statusCode()}")
        }

        val isPartialResume = resumeFromBytes > 0L && response.statusCode() == 206
        val startingBytes = if (isPartialResume) resumeFromBytes else 0L
        if (!isPartialResume && tempFile.exists()) {
            tempFile.delete()
        }

        val totalBytes = resolveTotalBytes(
            startingBytes = startingBytes,
            isPartialResume = isPartialResume,
            contentRangeHeader = response.headers().firstValue("Content-Range").orElse(null),
            contentLength = response.headers().firstValue("Content-Length").orElse(null)?.toLongOrNull(),
        )
        var downloadedBytes = startingBytes
        onProgress(downloadedBytes, totalBytes)
        var lastProgressAt = System.currentTimeMillis()

        openStreams.track(response.body()).use { input ->
            BufferedOutputStream(FileOutputStream(tempFile, isPartialResume), IoBufferBytes).use { output ->
                val buffer = ByteArray(IoBufferBytes)
                while (true) {
                    ensureActive()
                    val read = input.read(buffer)
                    if (read < 0) break
                    if (read == 0) continue
                    output.write(buffer, 0, read)
                    downloadedBytes += read.toLong()
                    val now = System.currentTimeMillis()
                    if (now - lastProgressAt >= ProgressIntervalMs) {
                        lastProgressAt = now
                        onProgress(downloadedBytes, totalBytes)
                    }
                }
                output.flush()
            }
        }
        onProgress(downloadedBytes, totalBytes)
        totalBytes
    }

    private suspend fun downloadSegmented(
        request: DownloadPlatformRequest,
        tempFile: File,
        stateFile: File,
        state: SegmentState,
        openStreams: OpenStreams,
        onProgress: (Long, Long?) -> Unit,
    ): Long {
        val total = state.total
        onProgress(state.downloadedBytes(), total)

        FileChannel.open(tempFile.toPath(), StandardOpenOption.WRITE).use { channel ->
            try {
                coroutineScope {
                    val pending = ConcurrentLinkedQueue((0 until state.chunkCount).filter { !state.isChunkDone(it) })
                    val activeWorkers = AtomicInteger(minOf(SegmentedConnections, pending.size))
                    val hostLimited = AtomicBoolean(false)
                    // Returns normally when the queue is empty or this worker gave up its slot.
                    suspend fun runWorker() {
                        var limitRetries = 0
                        while (true) {
                            val index = pending.poll() ?: break
                            val run = mutableListOf(index)
                            if (hostLimited.get() && activeWorkers.get() == 1) {
                                // Alone on a host that limits connections (and often request
                                // rate): fetch the following untouched chunks in one request.
                                while (true) {
                                    val next = run.last() + 1
                                    if (next >= state.chunkCount || !state.isChunkUntouched(next) || !pending.remove(next)) break
                                    run += next
                                }
                            }
                            try {
                                downloadChunks(request, channel, state, run, openStreams)
                                limitRetries = 0
                            } catch (error: ConnectionLimitException) {
                                // The host caps connections per link (seen: 429 after two):
                                // give the chunks back and let the other connections finish.
                                hostLimited.set(true)
                                run.filterNot(state::isChunkDone).forEach(pending::add)
                                if (activeWorkers.tryLeave()) return
                                // Last connection: wait for the host instead of failing.
                                limitRetries += 1
                                if (limitRetries > ConnectionLimitRetries) throw error
                                delay(error.retryAfterMs ?: (2_000L * limitRetries))
                            }
                        }
                        activeWorkers.decrementAndGet()
                    }
                    val workers = List(activeWorkers.get()) { launch { runWorker() } }
                    val reporter = launch {
                        var lastStateWriteAt = System.currentTimeMillis()
                        while (isActive) {
                            delay(ProgressIntervalMs)
                            onProgress(state.downloadedBytes(), total)
                            val now = System.currentTimeMillis()
                            if (now - lastStateWriteAt >= SegmentStateIntervalMs) {
                                lastStateWriteAt = now
                                runCatching { state.write(stateFile) }
                            }
                        }
                    }
                    workers.forEach { it.join() }
                    // Chunks handed back by a worker that left after the others ran dry.
                    if (pending.isNotEmpty()) {
                        activeWorkers.set(1)
                        runWorker()
                    }
                    reporter.cancel()
                }
            } finally {
                // Always save where every chunk got to, so pause/failure resumes from there.
                runCatching { state.write(stateFile) }
            }
        }

        if (!state.isComplete()) error("Download ended before all parts were received")
        onProgress(total, total)
        return total
    }

    /**
     * Downloads consecutive chunks with one ranged request. Every chunk after the first must
     * be untouched, so the response maps linearly onto them.
     */
    private suspend fun downloadChunks(
        request: DownloadPlatformRequest,
        channel: FileChannel,
        state: SegmentState,
        indices: List<Int>,
        openStreams: OpenStreams,
    ) = coroutineScope {
        var attempt = 0
        val buffer = ByteBuffer.allocate(IoBufferBytes)
        val array = buffer.array()
        while (true) {
            ensureActive()
            var current = indices.indexOfFirst { !state.isChunkDone(it) }
            if (current < 0) break
            val position = state.chunkPosition(indices[current])
            val end = state.chunkEnd(indices.last())
            try {
                val response = sendDownloadRequest(request, position, end)
                val status = response.statusCode()
                val range = parseContentRange(response.headers().firstValue("Content-Range").orElse(null))
                if (status != 206 || range == null || range.start != position) {
                    response.body().close()
                    if (status in connectionLimitStatuses) {
                        val retryAfterSeconds = response.headers().firstValue("Retry-After").orElse(null)
                            ?.trim()?.toLongOrNull()
                        throw ConnectionLimitException(status, retryAfterSeconds?.times(1000L)?.coerceIn(500L, 30_000L))
                    }
                    if (status !in 200..299) error("Download failed with HTTP $status")
                    throw RangeNotHonoredException(status)
                }
                openStreams.track(response.body()).use { input ->
                    var writeAt = position
                    var remaining = end - position + 1
                    while (remaining > 0L) {
                        ensureActive()
                        // Fill the buffer before writing so the disk sees large writes.
                        var filled = 0
                        val want = minOf(array.size.toLong(), remaining).toInt()
                        while (filled < want) {
                            val read = input.read(array, filled, want - filled)
                            if (read < 0) break
                            filled += read
                        }
                        if (filled == 0) throw IOException("Connection closed early")
                        buffer.clear().limit(filled)
                        while (buffer.hasRemaining()) {
                            writeAt += channel.write(buffer, writeAt).toLong()
                        }
                        var unaccounted = filled.toLong()
                        while (unaccounted > 0L) {
                            val index = indices[current]
                            val taken = minOf(unaccounted, state.chunkEnd(index) - state.chunkPosition(index) + 1)
                            state.advance(index, taken)
                            unaccounted -= taken
                            if (state.isChunkDone(index) && current < indices.lastIndex) current += 1
                        }
                        remaining -= filled.toLong()
                        if (filled < want) throw IOException("Connection closed early")
                    }
                }
            } catch (error: RangeNotHonoredException) {
                throw error
            } catch (error: ConnectionLimitException) {
                throw error
            } catch (error: CancellationException) {
                throw error
            } catch (error: IOException) {
                ensureActive()
                attempt += 1
                if (attempt >= ChunkAttempts) throw error
                delay(500L * attempt)
            }
        }
    }

    actual fun removeFile(localFileUri: String?): Boolean {
        if (localFileUri.isNullOrBlank()) return false
        val file = localFileUri.toLocalFileOrNull() ?: return false
        return runCatching { file.delete() }.getOrDefault(false)
    }

    actual fun removePartialFile(destinationFileName: String): Boolean {
        val files = partialFilesFor(destinationFileName)
        // The repository calls this right after cancel(), while the download coroutine can
        // still hold the .part file open; on Windows File.delete() then fails silently. Wait
        // for that coroutine to finish (it also writes the segment state on the way out).
        val running = activeTasks[destinationFileName]
        if (running != null && !running.isCompleted) {
            running.invokeOnCompletion {
                cleanupExecutor.execute { deleteWithRetry(files, attemptsLeft = DeleteAttempts) }
            }
            return true
        }
        return deleteWithRetry(files, attemptsLeft = DeleteAttempts)
    }

    /**
     * Deletes .part and segment-state files that no saved download (in any profile) refers
     * to. [loadPayloads] returns the raw saved download lists.
     */
    internal fun scheduleOrphanSweep(loadPayloads: () -> List<String>) {
        if (orphanSweepScheduled) return
        orphanSweepScheduled = true
        cleanupExecutor.schedule({
            runCatching {
                val payloads = loadPayloads()
                val now = System.currentTimeMillis()
                downloadsDir.listFiles().orEmpty().forEach { file ->
                    val suffix = partialSuffixes.firstOrNull { file.name.endsWith(it) } ?: return@forEach
                    val baseName = file.name.removeSuffix(suffix)
                    if (baseName.isBlank() || activeTasks.containsKey(baseName)) return@forEach
                    // File names are sanitized to [A-Za-z0-9._ -], so they appear verbatim in the JSON.
                    if (payloads.any { it.contains(baseName) }) return@forEach
                    if (now - file.lastModified() < OrphanMinAgeMs) return@forEach
                    runCatching { file.delete() }
                }
            }
        }, OrphanSweepDelayMs, TimeUnit.MILLISECONDS)
    }

    private fun partialFilesFor(destinationFileName: String): List<File> =
        partialSuffixes.map { File(downloadsDir, destinationFileName + it) }

    /** Deletes now; whatever is still locked is retried in the background ~200 ms apart. */
    private fun deleteWithRetry(files: List<File>, attemptsLeft: Int): Boolean {
        val remaining = files.filter { it.exists() && !runCatching { it.delete() }.getOrDefault(false) }
        if (remaining.isEmpty()) return true
        if (attemptsLeft > 1) {
            cleanupExecutor.schedule(
                { deleteWithRetry(remaining, attemptsLeft - 1) },
                DeleteRetryDelayMs,
                TimeUnit.MILLISECONDS,
            )
        }
        return false
    }

    actual fun resolveLocalFileUri(localFileUri: String?, destinationFileName: String): String? {
        localFileUri
            ?.toLocalFileOrNull()
            ?.takeIf { it.exists() }
            ?.let { return it.toURI().toString() }

        val fileName = destinationFileName.trim().takeIf { it.isNotBlank() }
            ?: localFileUri?.toLocalFileOrNull()?.name?.takeIf { it.isNotBlank() }
            ?: return null
        return File(downloadsDir, fileName).takeIf { it.exists() }?.toURI()?.toString()
    }

    actual fun openDownloadsDirectory(): Boolean {
        val directory = downloadsDir
        val desktop = runCatching { Desktop.getDesktop() }.getOrNull()

        if (desktop != null && Desktop.isDesktopSupported() && desktop.isSupported(Desktop.Action.OPEN)) {
            val opened = runCatching { desktop.open(directory) }.isSuccess
            if (opened) return true
        }

        return openDirectoryWithPlatformCommand(directory)
    }

    private fun segmentStateFile(destinationFileName: String): File =
        File(downloadsDir, "$destinationFileName.part.segments")

    private fun sendDownloadRequest(
        request: DownloadPlatformRequest,
        rangeStart: Long?,
        rangeEnd: Long?,
    ): HttpResponse<InputStream> {
        val builder = HttpRequest.newBuilder()
            .uri(URI(request.sourceUrl))
            .timeout(Duration.ofSeconds(60))
            .GET()
        request.sourceHeaders.forEach { (key, value) ->
            // java.net.http refuses to set hop-by-hop headers such as Connection and fails
            // the whole download; Range is set below for resumes.
            if (key.isNotBlank() && value.isNotBlank() && key.trim().lowercase() !in skippedDownloadHeaders) {
                runCatching { builder.header(key.trim(), value) }
            }
        }
        if (rangeStart != null) {
            builder.header("Range", if (rangeEnd != null) "bytes=$rangeStart-$rangeEnd" else "bytes=$rangeStart-")
        }
        return desktopDownloadHttpClient.send(builder.build(), HttpResponse.BodyHandlers.ofInputStream())
    }
}

private val skippedDownloadHeaders = setOf(
    "connection", "content-length", "expect", "host", "upgrade", "keep-alive",
    "transfer-encoding", "te", "trailer", "proxy-connection", "range",
)

private class RangeNotHonoredException(status: Int) :
    IOException("Server stopped honoring byte ranges (HTTP $status)")

private val connectionLimitStatuses = setOf(403, 429, 503, 509)

private class ConnectionLimitException(status: Int, val retryAfterMs: Long?) :
    IOException("Download failed with HTTP $status")

/** Decrements unless this is the last worker; returns whether the caller may stop. */
private fun AtomicInteger.tryLeave(): Boolean {
    while (true) {
        val current = get()
        if (current <= 1) return false
        if (compareAndSet(current, current - 1)) return true
    }
}

/**
 * Fixed chunks of the file and how many bytes of each are on disk. Saved next to the .part
 * file as text: a header line, the total size, then "start end written" per chunk.
 */
private class SegmentState(
    val total: Long,
    private val starts: LongArray,
    private val ends: LongArray,
    private val written: AtomicLongArray,
) {
    val chunkCount: Int get() = starts.size

    fun chunkPosition(index: Int): Long = starts[index] + written.get(index)
    fun chunkEnd(index: Int): Long = ends[index]
    fun isChunkDone(index: Int): Boolean = chunkPosition(index) > ends[index]
    fun isChunkUntouched(index: Int): Boolean = written.get(index) == 0L
    fun advance(index: Int, bytes: Long) {
        written.addAndGet(index, bytes)
    }

    fun downloadedBytes(): Long {
        var sum = 0L
        for (i in 0 until written.length()) sum += written.get(i)
        return sum
    }

    fun isComplete(): Boolean = (0 until chunkCount).all(::isChunkDone)

    @Synchronized
    fun write(file: File) {
        val text = buildString {
            append(SegmentStateHeader).append('\n')
            append(total).append('\n')
            for (i in starts.indices) {
                append(starts[i]).append(' ').append(ends[i]).append(' ').append(written.get(i)).append('\n')
            }
        }
        val temp = File(file.parentFile, file.name + ".tmp")
        temp.writeText(text)
        if (!temp.renameTo(file)) {
            file.delete()
            temp.renameTo(file)
        }
    }

    companion object {
        fun create(total: Long): SegmentState {
            val chunkSize = maxOf(MinChunkBytes, (total + MaxChunks - 1) / MaxChunks)
            val count = ((total + chunkSize - 1) / chunkSize).toInt()
            val starts = LongArray(count) { it * chunkSize }
            val ends = LongArray(count) { minOf(total, (it + 1) * chunkSize) - 1 }
            return SegmentState(total, starts, ends, AtomicLongArray(count))
        }

        fun read(file: File): SegmentState? = runCatching {
            if (!file.exists()) return null
            val lines = file.readLines().filter { it.isNotBlank() }
            if (lines.size < 3 || lines[0] != SegmentStateHeader) return null
            val total = lines[1].trim().toLong()
            val rows = lines.drop(2).map { line -> line.trim().split(' ').map(String::toLong) }
            if (rows.any { it.size != 3 }) return null
            val starts = LongArray(rows.size) { rows[it][0] }
            val ends = LongArray(rows.size) { rows[it][1] }
            val written = AtomicLongArray(rows.size)
            rows.forEachIndexed { i, row -> written.set(i, row[2].coerceIn(0L, row[1] - row[0] + 1)) }
            if (starts[0] != 0L || ends.last() != total - 1) return null
            SegmentState(total, starts, ends, written)
        }.getOrNull()
    }
}

/** Response bodies in flight, closed on cancel so a blocked read returns promptly. */
private class OpenStreams {
    private val streams = mutableSetOf<InputStream>()
    @Volatile private var closed = false

    fun track(stream: InputStream): InputStream {
        synchronized(streams) {
            if (closed) {
                runCatching { stream.close() }
                throw CancellationException("Download cancelled")
            }
            streams += stream
        }
        return object : InputStream() {
            override fun read(): Int = stream.read()
            override fun read(b: ByteArray, off: Int, len: Int): Int = stream.read(b, off, len)
            override fun close() {
                synchronized(streams) { streams -= stream }
                stream.close()
            }
        }
    }

    fun closeAll() {
        val snapshot = synchronized(streams) {
            closed = true
            streams.toList().also { streams.clear() }
        }
        snapshot.forEach { runCatching { (it as Closeable).close() } }
    }
}

private fun openDirectoryWithPlatformCommand(directory: File): Boolean {
    val osName = System.getProperty("os.name").orEmpty().lowercase()
    val command = when {
        osName.contains("mac") -> listOf("open", directory.absolutePath)
        osName.contains("win") -> listOf("explorer", directory.absolutePath)
        else -> listOf("xdg-open", directory.absolutePath)
    }
    return runCatching { ProcessBuilder(command).start() }.isSuccess
}

private class DesktopDownloadsTaskHandle(
    private val job: Job,
    private val openStreams: OpenStreams,
) : DownloadsTaskHandle {
    override fun cancel() {
        job.cancel()
        openStreams.closeAll()
    }
}

private fun String.toLocalFileOrNull(): File? =
    runCatching {
        if (startsWith("file:")) {
            File(URI(this))
        } else {
            File(this)
        }
    }.getOrNull()

private fun resolveTotalBytes(
    startingBytes: Long,
    isPartialResume: Boolean,
    contentRangeHeader: String?,
    contentLength: Long?,
): Long? {
    parseContentRangeTotal(contentRangeHeader)?.let { return it }
    val normalizedLength = contentLength?.takeIf { it > 0L } ?: return null
    return if (isPartialResume && startingBytes > 0L) {
        startingBytes + normalizedLength
    } else {
        normalizedLength
    }
}

private fun parseContentRangeTotal(headerValue: String?): Long? {
    val value = headerValue?.trim().orEmpty()
    if (value.isBlank()) return null
    val slashIndex = value.lastIndexOf('/')
    if (slashIndex == -1 || slashIndex == value.lastIndex) return null
    val totalPart = value.substring(slashIndex + 1).trim()
    if (totalPart == "*") return null
    return totalPart.toLongOrNull()?.takeIf { it > 0L }
}

private class ContentRange(val start: Long, val end: Long, val total: Long?)

/** Parses "bytes 0-99/1000" (total may be "*"). */
private fun parseContentRange(headerValue: String?): ContentRange? {
    val value = headerValue?.trim()?.removePrefix("bytes")?.trim() ?: return null
    val dash = value.indexOf('-')
    val slash = value.indexOf('/')
    if (dash <= 0 || slash <= dash) return null
    val start = value.substring(0, dash).trim().toLongOrNull() ?: return null
    val end = value.substring(dash + 1, slash).trim().toLongOrNull() ?: return null
    return ContentRange(start, end, parseContentRangeTotal(value))
}
