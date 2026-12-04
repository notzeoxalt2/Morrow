package com.nuvio.app.features.player

import co.touchlab.kermit.Logger
import com.nuvio.app.features.streams.isKnownUnseekableUrl
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Download-ahead cache for progressive media whose host ignores HTTP Range (always 200 + full body).
 *
 * One background download per URL+headers streams the whole file from byte 0 into a temp file;
 * the local proxy then answers every Range request from that file (206 + Content-Range), waiting
 * for the download to reach the requested bytes. Players therefore see a normal seekable source.
 *
 * Kept in sync with the desktop copy (desktopMain/.../SeekAheadCache.kt); only [defaultRoot] differs.
 */
internal object SeekAheadCache {
    private val log = Logger.withTag("SeekAheadCache")

    private const val MAX_ENTRIES = 2
    private const val MAX_FILE_AGE_MS = 6L * 60 * 60 * 1000
    private const val IDLE_TIMEOUT_MS = 2L * 60 * 1000
    private const val MAX_CACHE_BYTES = 8L * 1024 * 1024 * 1024
    private const val MIN_FREE_CAP_BYTES = 64L * 1024 * 1024
    private const val MIN_DETECTED_SIZE = 2L * 1024 * 1024
    private const val HEADER_WAIT_MS = 30_000L
    private const val STALL_TIMEOUT_MS = 120_000L
    private const val POLL_MS = 100L
    private const val DOWNLOAD_BUFFER = 1024 * 1024
    private const val SERVE_BUFFER = 256 * 1024

    private val IGNORED_HEADERS = setOf(
        "x-morrow-playlist-xor", "x-morrow-video-quality", "host", "connection",
        "content-length", "transfer-encoding", "accept-encoding", "range",
    )

    /** Overrides the cache directory (tests / platform init). */
    @Volatile
    var rootDirOverride: File? = null

    // MainActivity sets rootDirOverride to context.cacheDir/morrow-seek-cache; java.io.tmpdir is the
    // app cache dir on Android anyway, so this fallback lands in the same place.
    private fun defaultRoot(): File = File(System.getProperty("java.io.tmpdir") ?: "/data/local/tmp", "morrow-seek-cache")

    private fun root(): File = rootDirOverride ?: defaultRoot()

    private class Entry(val key: String, val url: String, val file: File, val capBytes: Long) {
        val signal = Object()
        @Volatile var total = -1L
        @Volatile var contentType: String? = null
        @Volatile var downloaded = 0L
        @Volatile var headersReady = false
        @Volatile var finished = false
        @Volatile var cancelled = false
        @Volatile var capped = false
        @Volatile var rejected = false
        @Volatile var lastAccess = System.currentTimeMillis()
        @Volatile var call: Call? = null
        @Volatile var response: Response? = null
        val readers = AtomicInteger(0)

        val complete: Boolean get() = finished && total >= 0 && downloaded >= total
        fun touch() { lastAccess = System.currentTimeMillis() }
        fun signalAll() = synchronized(signal) { signal.notifyAll() }
        fun await(ms: Long) = synchronized(signal) { signal.wait(ms) }
    }

    private val lock = Any()
    private val entries = LinkedHashMap<String, Entry>()
    private val cacheModeKeys = object : LinkedHashMap<String, Boolean>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>): Boolean = size > 256
    }
    private val rejectedKeys = object : LinkedHashMap<String, Boolean>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>): Boolean = size > 256
    }

    @Volatile
    private var initialized = false

    private fun ensureInitialized() {
        if (initialized) return
        synchronized(lock) {
            if (initialized) return
            initialized = true
            runCatching {
                val now = System.currentTimeMillis()
                root().listFiles()?.forEach { f ->
                    if (f.isFile && now - f.lastModified() > MAX_FILE_AGE_MS) f.delete()
                }
            }.onFailure { log.w { "Seek cache cleanup failed: ${it.javaClass.simpleName}" } }
            runCatching {
                Executors.newSingleThreadScheduledExecutor { r ->
                    Thread(r, "morrow-seek-cache-sweep").apply { isDaemon = true }
                }.scheduleWithFixedDelay({ runCatching { sweep() } }, 30, 30, TimeUnit.SECONDS)
            }
        }
    }

    // ---------------------------------------------------------------- decisions (cheap)

    fun cacheKey(url: String, headers: Map<String, String>): String =
        url + "\n" + upstreamHeaders(headers).entries
            .sortedBy { it.key.lowercase() }
            .joinToString("\n") { "${it.key.lowercase()}:${it.value}" }

    /** True when requests for [url] should be answered from the cache without a pass-through attempt. */
    fun isCacheMode(url: String, headers: Map<String, String>): Boolean {
        val known = isKnownUnseekableUrl(url)
        val hasAny = synchronized(lock) { cacheModeKeys.isNotEmpty() }
        if (!known && !hasAny) return false
        val key = cacheKey(url, headers)
        return synchronized(lock) { !rejectedKeys.containsKey(key) && (known || cacheModeKeys.containsKey(key)) }
    }

    fun rangeStart(rangeHeader: String?): Long {
        if (rangeHeader.isNullOrBlank()) return 0L
        val spec = rangeHeader.trim().substringAfter("bytes=", "").substringBefore(',').trim()
        if (spec.startsWith("-")) return 1L // suffix range: never offset 0
        return spec.substringBefore('-').trim().toLongOrNull() ?: 0L
    }

    /**
     * Upstream answered a pass-through request with 200 although the client wanted an offset
     * (or the host is known to ignore ranges): switch this URL to cache mode.
     */
    fun shouldSwitch(url: String, rangeHeader: String?, response: Response): Boolean {
        if (response.code != 200) return false
        val length = response.body?.contentLength() ?: -1L
        if (length <= 0) return false
        val encoding = response.header("Content-Encoding").orEmpty()
        if (encoding.isNotBlank() && !encoding.equals("identity", ignoreCase = true)) return false
        val known = isKnownUnseekableUrl(url)
        if (!known && (rangeStart(rangeHeader) <= 0 || length < MIN_DETECTED_SIZE)) return false
        return looksLikePlainMedia(response)
    }

    private fun looksLikePlainMedia(response: Response): Boolean {
        val type = response.header("Content-Type").orEmpty()
        if (type.contains("mpegurl", true) || type.contains("dash+xml", true) || type.startsWith("text/", true)) return false
        val peek = runCatching { response.peekBody(16).bytes() }.getOrNull() ?: return false
        val text = peek.toString(StandardCharsets.ISO_8859_1).removePrefix("ï»¿").trimStart()
        if (text.startsWith("#EXTM3U") || text.startsWith("<?xml") || text.startsWith("<MPD", true) ||
            text.startsWith("<!DOCTYPE", true) || text.startsWith("<html", true)
        ) return false
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a)
        if (peek.size >= 8 && peek.copyOfRange(0, 8).contentEquals(png)) return false
        return true
    }

    /** Fraction of [url] downloaded into the cache, or null when it is not being cached. */
    fun cachedFraction(url: String): Float? = synchronized(lock) {
        entries.values.firstOrNull { it.url == url }?.let { e ->
            if (e.total > 0) (e.downloaded.toDouble() / e.total).toFloat().coerceIn(0f, 1f) else null
        }
    }

    // ---------------------------------------------------------------- serving

    /**
     * Answers the request from the cache. Returns false (nothing written) when the cache cannot
     * handle it, so the caller can fall back to pass-through. When [opened] is given (a 200
     * response from byte 0) and this returns true, the cache owns and closes it; when false,
     * [opened] is untouched.
     */
    fun serve(
        out: OutputStream,
        method: String,
        url: String,
        headers: Map<String, String>,
        rangeHeader: String?,
        client: OkHttpClient,
        opened: Response?,
    ): Boolean {
        var owned = false
        var headersSent = false
        var entry: Entry? = null
        try {
            ensureInitialized()
            val key = cacheKey(url, headers)
            val e = obtainEntry(key, url, headers, client, opened) ?: return false
            owned = true
            entry = e
            e.readers.incrementAndGet()
            e.touch()
            val deadline = System.currentTimeMillis() + HEADER_WAIT_MS
            while (!e.headersReady && !e.finished && System.currentTimeMillis() < deadline) e.await(POLL_MS)
            val total = e.total
            if (!e.headersReady || total < 0) {
                synchronized(lock) {
                    if (e.rejected) rejectedKeys[key] = true
                    cacheModeKeys.remove(key)
                    if (entries[key] === e) removeLocked(e)
                }
                if (opened == null) return false
                out.write("HTTP/1.1 502 Bad Gateway\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray(StandardCharsets.UTF_8))
                out.flush()
                return true
            }

            val isHead = method.equals("HEAD", ignoreCase = true)
            val parsed = parseRange(rangeHeader, total)
            if (parsed == null && !rangeHeader.isNullOrBlank() && rangeStart(rangeHeader) >= total) {
                out.write(
                    ("HTTP/1.1 416 Range Not Satisfiable\r\nContent-Range: bytes */$total\r\nAccept-Ranges: bytes\r\n" +
                        "Content-Length: 0\r\nConnection: close\r\n\r\n").toByteArray(StandardCharsets.UTF_8),
                )
                out.flush()
                return true
            }
            val start = parsed?.first ?: 0L
            // Matroska players read tags/chapters/index from the END of the file while opening.
            // Without range support that part arrives only after the whole download (hours for a
            // 20 GB file), so the player sat on "Buffering…". Answer those tail lookups at once
            // with 416: the demuxer treats it as "element unavailable" and starts playing.
            if (parsed != null && !e.finished && total - start <= TAIL_PROBE_BYTES &&
                start > e.downloaded + TAIL_PROBE_BYTES && isMatroska(e)
            ) {
                log.i { "Seek cache: tail lookup at ${start}/${total} not downloaded yet; answering 416" }
                out.write(
                    ("HTTP/1.1 416 Range Not Satisfiable
Content-Range: bytes */$total
" +
                        "Content-Length: 0
Connection: close

").toByteArray(StandardCharsets.UTF_8),
                )
                out.flush()
                return true
            }
            val end = parsed?.second ?: (total - 1)
            val length = if (total == 0L) 0L else end - start + 1
            val sb = StringBuilder()
            sb.append(if (parsed != null) "HTTP/1.1 206 Partial Content\r\n" else "HTTP/1.1 200 OK\r\n")
            sb.append("Content-Type: ").append(e.contentType?.takeIf { it.isNotBlank() } ?: "application/octet-stream").append("\r\n")
            sb.append("Content-Length: ").append(length).append("\r\n")
            if (parsed != null) sb.append("Content-Range: bytes ").append(start).append('-').append(end).append('/').append(total).append("\r\n")
            sb.append("Accept-Ranges: bytes\r\n")
            sb.append("Access-Control-Allow-Origin: *\r\n")
            sb.append("Access-Control-Allow-Headers: *\r\n")
            sb.append("Connection: close\r\n\r\n")
            out.write(sb.toString().toByteArray(StandardCharsets.UTF_8))
            out.flush()
            headersSent = true
            if (isHead || length <= 0) return true
            streamFromFile(e, out, start, end)
            return true
        } catch (t: Throwable) {
            if (!headersSent && (opened == null || !owned)) {
                log.w { "Seek cache unavailable, using pass-through: ${t.javaClass.simpleName}" }
                return false
            }
            if (!headersSent) {
                runCatching {
                    out.write("HTTP/1.1 502 Bad Gateway\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray(StandardCharsets.UTF_8))
                    out.flush()
                }
            }
            // Client went away (seek/stop) or the download failed mid-response: just end it.
            return true
        } finally {
            entry?.let { it.readers.decrementAndGet(); it.touch() }
        }
    }

    private const val TAIL_PROBE_BYTES = 64L * 1024 * 1024

    private fun isMatroska(e: Entry): Boolean = e.downloaded >= 4 && runCatching {
        RandomAccessFile(e.file, "r").use { raf ->
            val b = ByteArray(4); raf.readFully(b)
            b[0] == 0x1A.toByte() && b[1] == 0x45.toByte() && b[2] == 0xDF.toByte() && b[3] == 0xA3.toByte()
        }
    }.getOrDefault(false)

    private fun parseRange(rangeHeader: String?, total: Long): Pair<Long, Long>? {
        if (rangeHeader.isNullOrBlank() || total <= 0) return null
        val spec = rangeHeader.trim().substringAfter("bytes=", "").substringBefore(',').trim()
        if (spec.isEmpty()) return null
        return if (spec.startsWith("-")) {
            val suffix = spec.removePrefix("-").trim().toLongOrNull() ?: return null
            if (suffix <= 0) null else (total - suffix).coerceAtLeast(0) to total - 1
        } else {
            val start = spec.substringBefore('-').trim().toLongOrNull() ?: return null
            val endRaw = spec.substringAfter('-', "").trim().toLongOrNull()
            if (start >= total) return null
            val end = (endRaw ?: (total - 1)).coerceAtMost(total - 1)
            if (end < start) null else start to end
        }
    }

    private fun streamFromFile(e: Entry, out: OutputStream, start: Long, end: Long) {
        RandomAccessFile(e.file, "r").use { raf ->
            val buf = ByteArray(SERVE_BUFFER)
            var pos = start
            var lastProgress = System.currentTimeMillis()
            var lastDownloaded = e.downloaded
            while (pos <= end) {
                val available = e.downloaded
                if (pos >= available) {
                    if (e.finished || e.cancelled) break // failed, capped or evicted: end the response
                    if (available != lastDownloaded) {
                        lastDownloaded = available
                        lastProgress = System.currentTimeMillis()
                    } else if (System.currentTimeMillis() - lastProgress > STALL_TIMEOUT_MS) {
                        break
                    }
                    e.touch()
                    e.await(POLL_MS)
                    continue
                }
                val want = minOf(buf.size.toLong(), available - pos, end - pos + 1).toInt()
                raf.seek(pos)
                val n = raf.read(buf, 0, want)
                if (n <= 0) {
                    e.await(POLL_MS)
                    continue
                }
                out.write(buf, 0, n)
                pos += n
                e.touch()
            }
            out.flush()
        }
    }

    // ---------------------------------------------------------------- entries / download

    private fun obtainEntry(
        key: String,
        url: String,
        headers: Map<String, String>,
        client: OkHttpClient,
        opened: Response?,
    ): Entry? {
        val created: Entry
        synchronized(lock) {
            entries[key]?.let { existing ->
                if (!existing.cancelled && (!existing.finished || existing.complete || existing.capped)) {
                    opened?.let { runCatching { it.close() } }
                    cacheModeKeys[key] = true
                    existing.touch()
                    entries.remove(key); entries[key] = existing // keep insertion order = recency
                    return existing
                }
                removeLocked(existing)
            }
            if (opened != null && (opened.body?.contentLength() ?: -1L) <= 0) return null
            while (entries.size >= MAX_ENTRIES) {
                val victim = entries.values.sortedWith(
                    compareBy<Entry>({ if (it.readers.get() > 0) 1 else 0 }, { it.lastAccess }),
                ).first()
                log.i { "Evicting seek cache entry" }
                removeLocked(victim)
            }
            val dir = root()
            if (!dir.isDirectory && !dir.mkdirs()) return null
            val othersBytes = entries.values.sumOf { it.downloaded }
            val budget = minOf(MAX_CACHE_BYTES, dir.usableSpace / 2) - othersBytes
            if (budget < MIN_FREE_CAP_BYTES) {
                log.w { "Not enough free space for seek cache" }
                return null
            }
            val file = File.createTempFile("seek-", ".bin", dir)
            file.deleteOnExit()
            created = Entry(key, url, file, budget)
            if (opened != null) {
                created.response = opened
                created.total = opened.body?.contentLength() ?: -1L
                created.contentType = opened.header("Content-Type")
                created.headersReady = true
            }
            entries[key] = created
            cacheModeKeys[key] = true
        }
        log.i { "Seek cache: downloading ahead (no range support upstream)" }
        val thread = Thread({ download(created, headers, client) }, "morrow-seek-cache-dl")
        thread.isDaemon = true
        thread.start()
        return created
    }

    private fun upstreamHeaders(headers: Map<String, String>): Map<String, String> =
        headers.filterKeys { it.lowercase() !in IGNORED_HEADERS && it.isNotBlank() }

    private const val HEAD_PATCH_BYTES = 256 * 1024

    /**
     * In a Matroska file (EBML magic 1A45DFA3), rewrite SeekHead entries that point at Cues
     * (SeekID 53AB, size 84, value 1C53BB6B) to an unknown ID so the player doesn't seek there.
     */
    internal fun hideMatroskaCuesPointer(bytes: ByteArray) {
        if (bytes.size < 4 || bytes[0] != 0x1A.toByte() || bytes[1] != 0x45.toByte() ||
            bytes[2] != 0xDF.toByte() || bytes[3] != 0xA3.toByte()) return
        val pattern = byteArrayOf(0x53, 0xAB.toByte(), 0x84.toByte(), 0x1C, 0x53, 0xBB.toByte(), 0x6B)
        var i = 0
        while (i <= bytes.size - pattern.size) {
            var match = true
            for (j in pattern.indices) if (bytes[i + j] != pattern[j]) { match = false; break }
            if (match) {
                bytes[i + 6] = 0x00 // 1C53BB00: not a Matroska element ID, so the entry is ignored
                i += pattern.size
            } else {
                i++
            }
        }
    }

    private fun download(e: Entry, headers: Map<String, String>, client: OkHttpClient) {
        var resp: Response? = e.response
        try {
            if (resp == null) {
                val builder = Request.Builder().url(e.url).get().header("Accept-Encoding", "identity")
                upstreamHeaders(headers).forEach { (name, value) -> builder.header(name, value) }
                val call = client.newCall(builder.build())
                e.call = call
                if (e.cancelled) return
                resp = call.execute()
                e.response = resp
                if (resp.code !in 200..299) return
                if (!looksLikePlainMedia(resp)) {
                    e.rejected = true
                    return
                }
                val encoding = resp.header("Content-Encoding").orEmpty()
                if (encoding.isNotBlank() && !encoding.equals("identity", true)) {
                    e.rejected = true
                    return
                }
                var total = resp.body?.contentLength() ?: -1L
                if (resp.code == 206) {
                    val cr = resp.header("Content-Range").orEmpty()
                    val crStart = cr.substringAfter("bytes", "").trim().substringBefore('-').toLongOrNull()
                    if (crStart != 0L) return
                    total = cr.substringAfter('/', "").trim().toLongOrNull() ?: -1L
                }
                if (total <= 0) {
                    e.rejected = true
                    return
                }
                e.total = total
                e.contentType = resp.header("Content-Type")
                e.headersReady = true
                e.signalAll()
            }
            val body = resp.body ?: return
            FileOutputStream(e.file).use { fos ->
                body.byteStream().use { input ->
                    val buf = ByteArray(DOWNLOAD_BUFFER)
                    // Matroska: ExoPlayer jumps to the Cues (seek index) before playing. On these
                    // hosts the Cues sit at the end of a multi-GB file that can only be read in
                    // order, so playback would never start. Hide the Cues pointer in the SeekHead
                    // so ExoPlayer plays from the start (seeking then falls back to another copy).
                    val head = java.io.ByteArrayOutputStream()
                    var headDone = false
                    fun flushHead() {
                        val bytes = head.toByteArray()
                        hideMatroskaCuesPointer(bytes)
                        fos.write(bytes)
                        e.downloaded += bytes.size
                        e.signalAll()
                        headDone = true
                    }
                    while (!e.cancelled) {
                        val room = e.capBytes - e.downloaded
                        if (room <= 0) {
                            e.capped = true
                            log.w { "Seek cache size limit reached; seeking past ${e.downloaded} bytes is unavailable" }
                            break
                        }
                        val n = input.read(buf, 0, minOf(buf.size.toLong(), room).toInt())
                        if (n < 0) break
                        if (n == 0) continue
                        if (!headDone) {
                            head.write(buf, 0, n)
                            if (head.size() >= HEAD_PATCH_BYTES) flushHead()
                            continue
                        }
                        fos.write(buf, 0, n)
                        e.downloaded += n
                        e.signalAll()
                        if (e.readers.get() == 0 && System.currentTimeMillis() - e.lastAccess > IDLE_TIMEOUT_MS) {
                            log.i { "Seek cache idle for 2 min; cancelling download" }
                            synchronized(lock) { if (entries[e.key] === e) removeLocked(e) }
                            break
                        }
                    }
                    if (!headDone && head.size() > 0) flushHead()
                }
            }
        } catch (t: Throwable) {
            if (!e.cancelled) log.w { "Seek cache download failed: ${t.javaClass.simpleName}" }
        } finally {
            runCatching { resp?.close() }
            e.finished = true
            e.signalAll()
            if (e.cancelled) runCatching { e.file.delete() }
        }
    }

    /** Caller holds [lock]. Cancels the download and deletes the file. */
    private fun removeLocked(e: Entry) {
        entries.remove(e.key)
        e.cancelled = true
        runCatching { e.call?.cancel() }
        runCatching { e.response?.close() }
        e.signalAll()
        runCatching { e.file.delete() } // may fail while still open on Windows; sweep retries
    }

    private fun sweep() {
        val now = System.currentTimeMillis()
        synchronized(lock) {
            entries.values.filter { it.readers.get() == 0 && now - it.lastAccess > IDLE_TIMEOUT_MS }
                .forEach { removeLocked(it) }
            val live = entries.values.map { it.file.absolutePath }.toSet()
            runCatching {
                root().listFiles()?.forEach { f ->
                    // Orphans: files whose delete failed earlier (still open on Windows) or crashed sessions.
                    if (f.isFile && f.name.startsWith("seek-") && f.absolutePath !in live &&
                        now - f.lastModified() > IDLE_TIMEOUT_MS
                    ) f.delete()
                }
            }
        }
    }
}
